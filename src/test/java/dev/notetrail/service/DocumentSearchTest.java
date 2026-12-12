package dev.notetrail.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.notetrail.api.ApiValidationException;
import dev.notetrail.api.Hit;
import dev.notetrail.api.NoteTrailController;
import dev.notetrail.api.SearchRequest;
import dev.notetrail.store.DocumentRepository;
import dev.notetrail.text.SearchTokenizer;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class DocumentSearchTest {
  @Test
  void scopesCandidatesBeforeRankingAndKeepsGlobalSearch() throws Exception {
    var db =
        new EmbeddedDatabaseBuilder()
            .generateUniqueName(true)
            .setType(EmbeddedDatabaseType.H2)
            .addScript("classpath:schema.sql")
            .build();
    try {
      var repository = new DocumentRepository(new JdbcTemplate(db));
      var first = repository.create("one", List.of("java java java"));
      var second = repository.create("two", List.of("java and python"));
      var search = new SearchService(repository, new SearchTokenizer());
      var controller = new NoteTrailController(null, search, null);
      var mapper = new ObjectMapper();
      var request =
          mapper.readValue(
              """
          {"query":"java", "topK":1, "documentId":%d}
          """
                  .formatted(second.id()),
              SearchRequest.class);
      assertThat(controller.search(request).hits())
          .extracting(Hit::documentId)
          .containsExactly(second.id());
      assertThat(search.search("java", 1)).extracting(Hit::documentId).containsExactly(first.id());
      assertThat(search.search("java", 2, Long.MAX_VALUE)).isEmpty();
      assertThat(search.search("python", 2, first.id())).isEmpty();
      var global =
          mapper.readValue(
              """
          {"query":"java"}
          """,
              SearchRequest.class);
      assertThat(controller.search(global).hits()).hasSize(2);
      var strict =
          mapper.readValue(
              """
              {"query":"java python", "matchAll":true}
              """,
              SearchRequest.class);
      var expected =
          search.search("java python", 5).stream()
              .filter(hit -> hit.documentId() == second.id())
              .toList();
      assertThat(expected).hasSize(1);
      assertThat(controller.search(strict).hits()).isEqualTo(expected);
      assertThat(search.search("java java", 5, null, 10, true)).hasSize(2);
      assertThat(search.search("absent", 5, null, 10, true)).isEmpty();
      assertThatThrownBy(() -> RequestValues.matchAll(mapper.readTree("1")))
          .isInstanceOf(ApiValidationException.class);
    } finally {
      db.shutdown();
    }
  }

  @Test
  void perNoteCapBackfillsFromLowerScoringNotesWithoutChangingScores() throws Exception {
    var db =
        new EmbeddedDatabaseBuilder()
            .generateUniqueName(true)
            .setType(EmbeddedDatabaseType.H2)
            .addScript("classpath:schema.sql")
            .build();
    try {
      var repository = new DocumentRepository(new JdbcTemplate(db));
      var first = repository.create("one", List.of("java java", "java java"));
      var second = repository.create("two", List.of("java and python"));
      var search = new SearchService(repository, new SearchTokenizer());
      var controller = new NoteTrailController(null, search, null);
      var mapper = new ObjectMapper();
      var request =
          mapper.readValue(
              """
          {"query":"java","topK":2,"maxPerDocument":1}
          """,
              SearchRequest.class);
      var global = search.search("java", 3);
      assertThat(global)
          .extracting(Hit::documentId)
          .containsExactly(first.id(), first.id(), second.id());
      assertThat(controller.search(request).hits()).containsExactly(global.get(0), global.get(2));
      assertThat(search.search("java", 2, first.id(), 1)).hasSize(1);
      for (String bad : List.of("0", "11", "2.5", "\"1\"", "true", "4294967297")) {
        var value = mapper.readTree(bad);
        assertThatThrownBy(() -> RequestValues.maxPerDocument(value))
            .isInstanceOf(ApiValidationException.class);
      }
      assertThat(RequestValues.maxPerDocument(mapper.readTree("null"))).isEqualTo(10);
    } finally {
      db.shutdown();
    }
  }

  @Test
  void documentSelectorRejectsCoercionAndOverflow() throws Exception {
    var mapper = new ObjectMapper();
    for (String bad : List.of("0", "-1", "1.5", "\"2\"", "true", "9223372036854775808")) {
      var value = mapper.readTree(bad);
      assertThatThrownBy(() -> RequestValues.documentId(value))
          .isInstanceOf(ApiValidationException.class);
    }
    assertThat(RequestValues.documentId(mapper.readTree("null"))).isNull();
  }
}
