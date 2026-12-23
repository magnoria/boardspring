package com.sb.boardspring.controller;

import com.sb.boardspring.dto.PostRequest;
import com.sb.boardspring.dto.PostResponse;
import com.sb.boardspring.service.PostService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/posts")
public class PostController {

    private final PostService postService;

    public PostController(PostService postService){
        this.postService = postService;
    }

    // 게시글 생성
    @PostMapping
    public ResponseEntity<PostResponse> createPost(@RequestBody PostRequest request, @RequestHeader("Authorization") String authorizationHeader){
        PostResponse response = postService.createPost(request, authorizationHeader);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // 전체 출력
    @GetMapping
    public ResponseEntity<Page<PostResponse>> getAllPosts(
            @PageableDefault(size = 10, sort = "id" , direction = Sort.Direction.DESC)
            Pageable pageable,
            @RequestParam(defaultValue = "author") String searchType,
            @RequestParam(defaultValue = "") String keyword
    ){

        return ResponseEntity.ok(postService.getAllPosts(pageable, searchType, keyword));
    }

    // 개별 출력
    @GetMapping("/{postId}") // url로 구별후 출력, 수정, 삭제
    public ResponseEntity<PostResponse> getPost(@PathVariable Long postId){
        PostResponse response = postService.getPost(postId);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }

    // 조회수 올리기 (로그인하지 않아도 됨)
    @PostMapping("/{postId}/views")
    public java.util.Map<String, Long> addView(@PathVariable Long postId){
        return java.util.Map.of("viewCount", postService.addView(postId));
    }

    //수정
    @PutMapping("/{postId}")
    public ResponseEntity<PostResponse> updatePost(@PathVariable Long postId, @RequestBody PostRequest request, @RequestHeader("Authorization") String authorizationHeader){
        PostResponse response = postService.udatePost(postId, request, authorizationHeader);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }


    //삭제
    @DeleteMapping("/{postId}")
    public ResponseEntity<String> deletePost(@PathVariable Long postId, @RequestHeader("Authorization") String authorizationHeader){
        postService.deletePost(postId, authorizationHeader);
        return ResponseEntity.ok("삭제 완료");
    }



}
