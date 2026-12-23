package com.sb.boardspring;

import com.sb.boardspring.dto.PostResponse;
import com.sb.boardspring.entity.Comment;
import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.PostReaction;
import com.sb.boardspring.entity.ReactionType;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.CommentRepository;
import com.sb.boardspring.repository.PostReactionRepository;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import com.sb.boardspring.service.PostService;
import com.sb.boardspring.service.ReactionService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// 글 목록이 글 수와 상관없이 정해진 횟수만 DB 를 조회하는지 확인한다 (글마다 따로 세면 여기서 걸림)
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional
class PostListQueryTests {
    @Autowired PostService service;
    @Autowired ReactionService reactionService;
    @Autowired PostRepository posts;
    @Autowired UserRepository users;
    @Autowired CommentRepository comments;
    @Autowired PostReactionRepository reactions;
    @Autowired EntityManager em;
    @Autowired EntityManagerFactory factory;

    // 작성자가 모두 다른 글 10개. i 번째 글에 댓글 i 개
    @BeforeEach
    void setUp() {
        for (int i = 0; i < 10; i++) {
            User author = users.save(new User("목록작성자" + i, "post-list-" + i + "@example.test", "unused"));
            Post post = posts.save(new Post("목록 시험 " + i, "목록본문", author));
            for (int c = 0; c < i; c++) comments.save(new Comment(post, author, "댓글"));
            reactions.save(new PostReaction(post, author, ReactionType.values()[0]));
        }
        em.flush();
        em.clear();
    }

    @Test
    void listCountsCommentsWithoutOneQueryPerPost() {
        for (String[] search : new String[][]{{"author", ""}, {"author", "목록작성자"}, {"content", "목록본문"}}) {
            em.clear();
            Statistics stats = start();
            List<PostResponse> found = service.getAllPosts(
                    PageRequest.of(0, 10, Sort.by("id").descending()), search[0], search[1]).getContent();
            System.out.println("QUERIES list " + stats.getPrepareStatementCount());
            assertThat(found).extracting(PostResponse::getCommentCount)
                    .containsExactly(9L, 8L, 7L, 6L, 5L, 4L, 3L, 2L, 1L, 0L);
            assertThat(found.get(0).getUserName()).isEqualTo("목록작성자9");
            assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(4);   // 글+작성자, 전체 글 수, 반응 수, 댓글 수
        }
    }

    @Test
    void popularPostsAlsoUseAFixedNumberOfQueries() {
        Statistics stats = start();
        var popular = reactionService.popular(7, 10);
        System.out.println("QUERIES popular " + stats.getPrepareStatementCount());
        assertThat(popular).hasSize(10);
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3);
    }

    private Statistics start() {
        Statistics stats = factory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        return stats;
    }
}
