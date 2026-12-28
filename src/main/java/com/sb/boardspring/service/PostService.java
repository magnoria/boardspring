package com.sb.boardspring.service;

import com.sb.boardspring.dto.PostRequest;
import com.sb.boardspring.dto.PostResponse;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.jwt.JwtUtil;
import com.sb.boardspring.repository.CommentRepository;
import com.sb.boardspring.repository.PostReactionRepository;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PostService {

    public static final int MAX_TITLE = 200;
    public static final int MAX_CONTENT = 20_000;

    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;
    private final CommentRepository commentRepository;
    private final ActivityLogService activityLog;
    private final PostReactionRepository reactionRepository;
    private final ReactionService reactionService;
    private final com.sb.boardspring.repository.PostBookmarkRepository bookmarkRepository;
    private final NotificationService notifications;

    public PostService(PostRepository postRepository, UserRepository userRepository, JwtUtil jwtUtil,
                       CommentRepository commentRepository, ActivityLogService activityLog,
                       PostReactionRepository reactionRepository, ReactionService reactionService,
                       com.sb.boardspring.repository.PostBookmarkRepository bookmarkRepository,
                       NotificationService notifications){
        this.postRepository = postRepository;
        this.userRepository = userRepository;
        this.jwtUtil = jwtUtil;
        this.commentRepository = commentRepository;
        this.activityLog = activityLog;
        this.reactionRepository = reactionRepository;
        this.reactionService = reactionService;
        this.bookmarkRepository = bookmarkRepository;
        this.notifications = notifications;
    }

    //  토큰 확인
    private Long extractUserIdFromHeader(String authorizationHeader){
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")){
            throw new IllegalArgumentException("토큰이 없거나 형식이 올바르지 않습니다.");
        }

        String token = authorizationHeader.substring(7);
        return jwtUtil.getUserId(token);
    }

    // 화면에서도 확인하지만, API 를 직접 부르면 건너뛸 수 있으므로 서버에서 막는다
    private static String validTitle(PostRequest request) {
        String title = request.getTitle() == null ? "" : request.getTitle().strip();
        if (title.isEmpty()) throw new IllegalArgumentException("제목을 입력하세요.");
        if (title.length() > MAX_TITLE) throw new IllegalArgumentException("제목은 " + MAX_TITLE + "자 이하로 입력하세요.");
        return title;
    }

    private static String validContent(PostRequest request) {
        String content = request.getContent();
        if (content == null || content.isBlank()) throw new IllegalArgumentException("내용을 입력하세요.");
        if (content.length() > MAX_CONTENT) throw new IllegalArgumentException("내용은 " + MAX_CONTENT + "자 이하로 입력하세요.");
        return content;
    }

    // 글 수정 삭제 확인 함수
    private void validateOwner(Post post, Long userId){
        //System.out.println("post user id = " + post.getUser().getId());
        //System.out.println("token user id = " + userId);

        if (!post.getUser().getId().equals(userId)){
            throw new IllegalArgumentException("본인 글만 수정 또는 삭제할 수 있습니다..");
        }
    }



    // 생성
    public PostResponse createPost(PostRequest request, String authorizationHeader){
        //System.out.println("확인"+authorizationHeader);
       Long userId = extractUserIdFromHeader(authorizationHeader);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("해당 사용자를 찾을 수 없습니다."));

        Post post = new Post(
                validTitle(request),
                validContent(request),
                user
        );

        Post savePost = postRepository.save(post);
        activityLog.record(ActivityLogService.USER, "POST_CREATE", userId, "POST", savePost.getId(), savePost.getTitle());

        return PostResponse.from(savePost);
    }

    // 전체 출력
    public Page<PostResponse> getAllPosts(Pageable pageable, String searchType, String keyword){
        String term = keyword == null ? "" : keyword.trim();
        Page<Post> posts;
        if (term.isEmpty()) {
            posts = postRepository.findAll(pageable);
        } else if ("author".equals(searchType)) {
            posts = postRepository.findByUser_NameContainingIgnoreCase(term, pageable);
        } else if ("content".equals(searchType)) {
            posts = postRepository.findByContentContainingIgnoreCase(term, pageable);
        } else if ("title".equals(searchType)) {
            posts = postRepository.findByTitleContainingIgnoreCase(term, pageable);
        } else {
            throw new IllegalArgumentException("검색 대상은 작성자 이름, 제목 또는 본문이어야 합니다.");
        }

        // 목록에는 댓글 수와 반응 수도 함께. 둘 다 한 쪽의 글 id 로 한 번에 셈
        List<Long> ids = posts.map(Post::getId).getContent();
        java.util.Map<Long, Long> reactions = reactionService.countsFor(ids);
        java.util.Map<Long, Long> comments = reactionService.commentCountsFor(ids);
        return posts.map(p -> PostResponse.from(p, comments.getOrDefault(p.getId(), 0L),
                reactions.getOrDefault(p.getId(), 0L)));
    }

    //하나 출력
    public PostResponse getPost(Long postId){
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new IllegalArgumentException("해당 게시글이 존재하지 않습니다."));

        return PostResponse.from(post);
    }

    // 조회수 1 올리기. 같은 브라우저가 하루에 한 번만 부르도록 화면에서 거른다 (utils/post.js)
    @Transactional
    public long addView(Long postId){
        if (postRepository.addView(postId) == 0) {
            throw new IllegalArgumentException("해당 게시글이 존재하지 않습니다.");
        }
        return postRepository.viewCountOf(postId);
    }

    // 수정
    public PostResponse udatePost(Long postId, PostRequest request, String authorizationHeader){
        Long userId = extractUserIdFromHeader(authorizationHeader);

        Post post = postRepository.findById(postId)
                .orElseThrow(()-> new IllegalArgumentException("해당 게시글이 존재하지 않습니다."));

        validateOwner(post, userId);

        // 둘 다 확인한 뒤에 바꾼다
        String title = validTitle(request);
        String content = validContent(request);
        post.setTitle(title);
        post.setContent(content);

        Post updatePost = postRepository.save(post);
        activityLog.record(ActivityLogService.USER, "POST_UPDATE", userId, "POST", postId, updatePost.getTitle());

        return PostResponse.from(updatePost);
    }

    // 삭제 (댓글·반응도 같이)
    @Transactional
    public void deletePost(Long postId, String authorizationHeader){
        Long userId = extractUserIdFromHeader(authorizationHeader);

        Post post = postRepository.findById(postId).orElseThrow(()-> new IllegalArgumentException("해당 게시글이 존재하지 않습니다."));

        // 관리자는 다른 사람 글도 삭제 가능 (체험 계정으로 올라온 장난 글 정리용). 수정은 본인만
        boolean isAdmin = "ADMIN".equals(jwtUtil.getRole(authorizationHeader.substring(7)));
        if (!isAdmin) {
            validateOwner(post, userId);
        }

        boolean mine = post.getUser().getId().equals(userId);
        String detail = post.getTitle() + (mine ? "" : " (작성자 " + post.getUser().getName() + ")");
        commentRepository.deleteRepliesByPostId(postId);
        commentRepository.deleteByPostId(postId);
        reactionRepository.deleteByPostId(postId);
        bookmarkRepository.deleteByPostId(postId);
        notifications.postDeleted(postId);
        postRepository.delete(post);
        postRepository.flush();
        // 남의 글을 관리자가 지우면 "관리자 활동"
        activityLog.record(mine ? ActivityLogService.USER : ActivityLogService.ADMIN, "POST_DELETE",
                userId, "POST", postId, detail);
    }

}
