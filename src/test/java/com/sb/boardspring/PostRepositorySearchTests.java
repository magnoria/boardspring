package com.sb.boardspring;

import com.sb.boardspring.entity.Post;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.PostRepository;
import com.sb.boardspring.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class PostRepositorySearchTests {
    @Autowired PostRepository posts;
    @Autowired UserRepository users;

    @Test
    void searchesAuthorAndContentAcrossPages() {
        User mina = users.save(new User("Mina", "mina-search@example.test", "unused"));
        User other = users.save(new User("Other", "other-search@example.test", "unused"));
        posts.save(new Post("첫 글", "Spring 공부", mina));
        posts.save(new Post("둘째 글", "React 공부", mina));
        posts.save(new Post("셋째 글", "Spring 공부", other));
        posts.flush();

        var firstPage = posts.findByUser_NameContainingIgnoreCase("MIN", PageRequest.of(0, 1, Sort.by("id").descending()));
        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getContent()).extracting(Post::getTitle).containsExactly("둘째 글");
        assertThat(posts.findByUser_NameContainingIgnoreCase("min", PageRequest.of(1, 1, Sort.by("id").descending()))
                .getContent()).extracting(Post::getTitle).containsExactly("첫 글");
        assertThat(posts.findByContentContainingIgnoreCase("SPRING", PageRequest.of(0, 10))
                .getContent()).extracting(Post::getTitle).containsExactlyInAnyOrder("첫 글", "셋째 글");
    }

    @Test
    void searchesTitleIgnoringCaseAcrossPages() {
        User mina = users.save(new User("Mina", "mina-title@example.test", "unused"));
        posts.save(new Post("Spring 시작", "내용 하나", mina));
        posts.save(new Post("React 시작", "Spring 은 본문에만", mina));
        posts.save(new Post("나의 SPRING 정리", "내용 둘", mina));
        posts.flush();

        var newestFirst = Sort.by("id").descending();
        var firstPage = posts.findByTitleContainingIgnoreCase("sPrInG", PageRequest.of(0, 1, newestFirst));
        assertThat(firstPage.getTotalElements()).isEqualTo(2);
        assertThat(firstPage.getContent()).extracting(Post::getTitle).containsExactly("나의 SPRING 정리");
        assertThat(posts.findByTitleContainingIgnoreCase("sPrInG", PageRequest.of(1, 1, newestFirst))
                .getContent()).extracting(Post::getTitle).containsExactly("Spring 시작");
    }

    @Test
    void returnsEmptyPageForUnknownTitle() {
        User mina = users.save(new User("Mina", "mina-none@example.test", "unused"));
        posts.save(new Post("Spring 시작", "없는제목 은 본문에만", mina));
        posts.flush();

        var result = posts.findByTitleContainingIgnoreCase("없는제목", PageRequest.of(0, 10));
        assertThat(result.getTotalElements()).isZero();
        assertThat(result.getContent()).isEmpty();
    }
}
