package dev.notetrail.service;

import dev.notetrail.api.ApiValidationException;
import dev.notetrail.api.Hit;
import dev.notetrail.store.ChunkRecord;
import dev.notetrail.store.DocumentRepository;
import dev.notetrail.text.SearchTokenizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class SearchService {
  private static final double K1 = 1.2;
  private static final double B = 0.75;

  private final DocumentRepository documentRepository;
  private final SearchTokenizer tokenizer;

  public SearchService(DocumentRepository documentRepository, SearchTokenizer tokenizer) {
    this.documentRepository = documentRepository;
    this.tokenizer = tokenizer;
  }

  public List<Hit> search(String query, int topK) {
    return search(query, topK, null);
  }

  public List<Hit> search(String query, int topK, Long documentId) {
    return search(query, topK, documentId, 10);
  }

  public List<Hit> search(String query, int topK, Long documentId, int maxPerDocument) {
    return search(query, topK, documentId, maxPerDocument, false);
  }

  public List<Hit> search(
      String query, int topK, Long documentId, int maxPerDocument, boolean matchAll) {
    validateQuery(query);
    if (maxPerDocument < 1 || maxPerDocument > 10) {
      throw new ApiValidationException("maxPerDocument 必须在 1 到 10 之间。");
    }
    if (topK < 1 || topK > 10) {
      throw new ApiValidationException("topK 必须在 1 到 10 之间。");
    }
    List<String> queryTokens = tokenizer.tokenize(query);
    if (queryTokens.isEmpty()) {
      return List.of();
    }
    List<ChunkRecord> chunks =
        documentId == null
            ? documentRepository.findAllChunks()
            : documentRepository.findChunks(documentId);
    if (chunks.isEmpty()) {
      return List.of();
    }
    Set<String> uniqueTerms = new LinkedHashSet<>(queryTokens);
    Map<String, Integer> documentFrequencies = new HashMap<>();
    List<TokenizedChunk> candidates = new ArrayList<>();
    long totalTokens = 0;
    for (ChunkRecord chunk : chunks) {
      List<String> tokens = tokenizer.tokenize(chunk.text());
      totalTokens += tokens.size();
      Map<String, Integer> frequencies = new HashMap<>();
      for (String token : tokens) {
        if (uniqueTerms.contains(token)) {
          frequencies.merge(token, 1, Integer::sum);
        }
      }
      // The full scoped corpus contributes to BM25, even under matchAll.
      for (String term : frequencies.keySet()) {
        documentFrequencies.merge(term, 1, Integer::sum);
      }
      if (!frequencies.isEmpty() && (!matchAll || frequencies.size() == uniqueTerms.size())) {
        candidates.add(new TokenizedChunk(chunk, tokens.size(), frequencies));
      }
    }
    double averageLength = (double) totalTokens / chunks.size();
    List<Hit> hits = new ArrayList<>();
    for (TokenizedChunk chunk : candidates) {
      double score = score(chunk, uniqueTerms, documentFrequencies, chunks.size(), averageLength);
      if (score > 0.0) {
        ChunkRecord record = chunk.record();
        hits.add(
            new Hit(
                record.documentId(),
                record.title(),
                record.id(),
                record.position(),
                record.text(),
                score));
      }
    }
    hits.sort(
        Comparator.comparingDouble(Hit::score)
            .reversed()
            .thenComparingLong(Hit::documentId)
            .thenComparingInt(Hit::position));
    // Apply the per-note cap before taking topK, preserving the global BM25 order.
    Map<Long, Integer> counts = new HashMap<>();
    List<Hit> selected = new ArrayList<>();
    for (Hit hit : hits) {
      if (counts.merge(hit.documentId(), 1, Integer::sum) <= maxPerDocument) {
        selected.add(hit);
        if (selected.size() == topK) {
          break;
        }
      }
    }
    return List.copyOf(selected);
  }

  private void validateQuery(String query) {
    if (query == null || query.isBlank()) {
      throw new ApiValidationException("query 不能为空。");
    }
    if (query.codePointCount(0, query.length()) > 1000) {
      throw new ApiValidationException("query 最多 1000 个字符。");
    }
  }

  private double score(
      TokenizedChunk chunk,
      Set<String> queryTerms,
      Map<String, Integer> documentFrequencies,
      int corpusSize,
      double averageLength) {
    double score = 0.0;
    for (String term : queryTerms) {
      int frequency = chunk.frequencies().getOrDefault(term, 0);
      if (frequency == 0) {
        continue;
      }
      int documentFrequency = documentFrequencies.getOrDefault(term, 0);
      double inverseDocumentFrequency =
          Math.log(1.0 + (corpusSize - documentFrequency + 0.5) / (documentFrequency + 0.5));
      double denominator = frequency + K1 * (1.0 - B + B * chunk.length() / averageLength);
      score += inverseDocumentFrequency * frequency * (K1 + 1.0) / denominator;
    }
    return score;
  }

  private record TokenizedChunk(ChunkRecord record, int length, Map<String, Integer> frequencies) {}
}
