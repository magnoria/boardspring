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
}
