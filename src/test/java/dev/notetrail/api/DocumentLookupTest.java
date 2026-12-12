package dev.notetrail.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lookup;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class DocumentLookupTest {
  @Autowired private MockMvc http;

  @Test
  void locationResolvesUntilTheDocumentIsDeleted() throws Exception {
    var response =
        http.perform(
                post("/api/documents")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"Example\",\"text\":\"Hello world\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse();
    String location = response.getHeader("Location");
    http.perform(get(location))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Example"))
        .andExpect(jsonPath("$.chunkCount").value(1));
    http.perform(delete(location)).andExpect(status().isNoContent());
    http.perform(get(location)).andExpect(status().isNotFound());
  }
}
