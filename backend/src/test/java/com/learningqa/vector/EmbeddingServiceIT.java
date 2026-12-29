package com.learningqa.vector;

import com.learningqa.service.EmbeddingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 手动运行，需要本机 Ollama 已启动并安装 bge-m3。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class EmbeddingServiceIT {
    @Autowired
    private EmbeddingService embeddingService;

    @Test
    void ranksDeadlockAboveTcp() {
        double[] question = embeddingService.embed("几个进程各自占着资源，又一直等对方释放资源，这是什么现象？");
        double[] deadlock = embeddingService.embed("死锁是多个进程因相互等待对方占有的资源而无法继续执行的现象。");
        double[] tcp = embeddingService.embed("TCP 建立连接时使用三次握手来同步双方的初始序列号。");

        assertEquals(1024, question.length);
        assertEquals(1024, deadlock.length);
        assertEquals(1024, tcp.length);

        double deadlockScore = VectorMath.cosineSimilarity(question, deadlock);
        double tcpScore = VectorMath.cosineSimilarity(question, tcp);
        System.out.printf("dimensions=%d deadlock=%.6f tcp=%.6f%n", question.length, deadlockScore, tcpScore);
        assertTrue(deadlockScore > tcpScore, "死锁资料应该比 TCP 资料更符合这个问题");
    }
}
