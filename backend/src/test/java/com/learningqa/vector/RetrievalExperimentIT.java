package com.learningqa.vector;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningqa.document.DocumentChunker;
import com.learningqa.document.DocumentChunker.*;
import com.learningqa.document.PdfTextExtractor.PdfPage;
import com.learningqa.service.EmbeddingService;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** 手动运行。仅使用本机 Ollama 与内存索引，不能访问正式资料表。 */
class RetrievalExperimentIT {
    final ObjectMapper mapper = new ObjectMapper();
    final RestClient local = RestClient.create("http://127.0.0.1:11434");
    final EmbeddingService model = new EmbeddingService(local, "bge-m3");
    final DocumentChunker chunker = new DocumentChunker();
    record Query(String question, int page, int start, int end, double[] vector) {}
    record Index(Located source, double[] vector, Map<String,Integer> terms) {}
    record Score(Located source, double cosine, double bm25) {}
    static final Pattern WORD = Pattern.compile("[a-z0-9]+|[\\p{IsHan}]+");

    // 英文缩写按词，中文按相邻两字，避免引入额外分词服务。
    static Map<String,Integer> terms(String input) {
        var map = new HashMap<String,Integer>();
        var matcher = WORD.matcher(input.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String word = matcher.group();
            if (word.length() <= 2 || word.charAt(0) < 128) map.merge(word,1,Integer::sum);
            else for (int i=1;i<word.length();i++) map.merge(word.substring(i-1,i+1),1,Integer::sum);
        }
        return map;
    }

    static int length(Index doc) {
        return doc.terms().values().stream().mapToInt(Integer::intValue).sum();
    }

    static List<Score> rank(List<Index> index, Query query, boolean hybrid) {
        var df = new HashMap<String,Integer>();
        for (Index item : index) item.terms.keySet().forEach(t->df.merge(t,1,Integer::sum));
        double avg = Math.max(1,index.stream().mapToInt(RetrievalExperimentIT::length).average().orElse(1));
        var words = terms(query.question).keySet();
        List<Score> scores = new ArrayList<>();
        for (Index item : index) {
            double bm = 0;
            if (hybrid) for (String term : words) {
                int tf = item.terms.getOrDefault(term,0);
                if (tf == 0) continue;
                double idf = Math.log((index.size()+1.0)/(df.get(term)+0.5));
                bm += idf * tf * 2.2 / (tf + 1.2*(0.25+0.75*length(item)/avg));
            }
            scores.add(new Score(item.source,VectorMath.cosineSimilarity(query.vector,item.vector),bm));
        }
        scores.sort(Comparator.comparingDouble(Score::cosine).reversed());
        if (hybrid) {
            var lexical = scores.stream().filter(s->s.bm25>0)
                    .sorted(Comparator.comparingDouble(Score::bm25).reversed()).toList();
            var fusion = new HashMap<Score,Double>();
            for(int i=0;i<scores.size();i++) fusion.put(scores.get(i),1.0/(61+i));
            for(int i=0;i<lexical.size();i++) fusion.merge(lexical.get(i),1.0/(61+i),Double::sum);
            scores.sort(Comparator.<Score>comparingDouble(fusion::get).reversed());
        }
        return scores.stream().limit(5).toList();
    }

    @Test void compare() throws Exception {
        var input = Path.of(System.getProperty("corpus","src/test/resources/experiment/mini.json"));
        var data = mapper.readTree(input.toFile());
        String run = UUID.randomUUID().toString();
        Path out = Files.createDirectories(Path.of("../output/experiments",run));
        System.out.println("Experiment: "+out.toAbsolutePath());
        var pages = new ArrayList<PdfPage>();
        for (var text : data.required("pages")) pages.add(new PdfPage(pages.size()+1,text.asText()));
        var queries = new ArrayList<Query>();
        var info = mapper.createObjectNode().put("run",run).put("model",model.modelName())
                .put("version",data.required("version").asText()).put("topK",5);
        for (var m : local.get().uri("/api/tags").retrieve().body(JsonNode.class).path("models"))
            if (m.path("name").asText().equals("bge-m3:latest")) info.put("digest",m.path("digest").asText());
        mapper.writeValue(out.resolve("meta.json").toFile(),info);
        for (var q : data.required("questions")) {
            int page=q.get(1).asInt();
            String text=pages.get(page-1).text(), gold=q.get(2).asText(), question=q.get(0).asText();
            int pos=text.indexOf(gold);
            assertTrue(pos>=0 && !gold.isBlank() && text.lastIndexOf(gold)==pos,"依据必须能在本页唯一定位");
            queries.add(new Query(question,page,text.codePointCount(0,pos),
                    text.codePointCount(0,pos+gold.length()),model.embed(question)));
        }
        assertFalse(queries.isEmpty());
        var settings = new ArrayList<Settings>();
        for (int size : List.of(120,240,480,800)) settings.add(new Settings(Strategy.FIXED,size,40));
        for (int overlap : List.of(0,20,80)) settings.add(new Settings(Strategy.FIXED,240,overlap));
        for (var strategy : List.of(Strategy.PARAGRAPH,Strategy.TOPIC))
            settings.add(new Settings(strategy,240,40));
        var summary = out.resolve("summary.csv");
        Files.writeString(summary,"strategy,size,overlap,ranking,chunks,questions,hit5,mrr5,buildMs,rankMs\n");
        for (var s : settings) {
            String group = s.strategy()+"-"+s.size()+"-"+s.overlap();
            try {
                long start = System.nanoTime();
                var chunks = chunker.split(pages,s);
                var index = chunks.stream().map(item->new Index(item,model.embed(item.chunk().text()),
                        terms(item.chunk().text()))).toList();
                long build = (System.nanoTime()-start)/1_000_000;
                for (boolean hybrid : List.of(false,true)) {
                    var rows = mapper.createArrayNode();
                    double hits=0,rr=0;
                    long nanos=0;
                    String ranking=hybrid?"RRF":"VECTOR";
                    for (var q : queries) {
                        long before=System.nanoTime();
                        var scores=rank(index,q,hybrid);
                        long elapsed=System.nanoTime()-before;
                        nanos+=elapsed;
                        int first=IntStream.range(0,scores.size()).filter(i->{
                            Located loc=scores.get(i).source;
                            return loc.chunk().pageNumber()==q.page && loc.start()<=q.start && loc.end()>=q.end;
                        }).findFirst().orElse(-1)+1;
                        if(first>0) { hits++; rr+=1.0/first; }
                        rows.addObject().put("question",q.question).put("first",first).put("page",q.page)
                                .put("start",q.start).put("end",q.end).put("rankNanos",elapsed)
                                .set("top5",mapper.valueToTree(scores));
                    }
                    mapper.writeValue(out.resolve(group+"-"+ranking+".json").toFile(),rows);
                    Files.writeString(summary,String.format(Locale.ROOT,"%s,%d,%d,%s,%d,%d,%.4f,%.4f,%d,%.3f%n",
                            s.strategy(),s.size(),s.overlap(),ranking,index.size(),queries.size(),
                            hits/queries.size(),rr/queries.size(),build,nanos/1e6),StandardOpenOption.APPEND);
                }
            } catch(RuntimeException failure) {
                Files.writeString(out.resolve(group+"-error.txt"),failure.toString());
                throw failure;
            }
        }
        assertEquals(19,Files.readAllLines(summary).size());
    }
}
