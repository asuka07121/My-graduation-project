package com.learningqa.vector;

public final class VectorMath {
    private VectorMath() {}

    public static double cosineSimilarity(double[] a, double[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            throw new IllegalArgumentException("两个向量不能为空，且维度必须相同");
        }

        double scaleA = scaleFor(a);
        double scaleB = scaleFor(b);
        double dotProduct = 0;
        double normSquaredA = 0;
        double normSquaredB = 0;
        for (int i = 0; i < a.length; i++) {
            double x = a[i] / scaleA;
            double y = b[i] / scaleB;
            dotProduct += x * y;
            normSquaredA += x * x;
            normSquaredB += y * y;
        }

        double score = dotProduct / (Math.sqrt(normSquaredA) * Math.sqrt(normSquaredB));
        // 浮点舍入可能让结果略微超出 [-1, 1]。
        return Math.max(-1.0, Math.min(1.0, score));
    }

    private static double scaleFor(double[] vector) {
        double max = 0;
        for (double value : vector) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("向量分量必须是有限数值");
            }
            max = Math.max(max, Math.abs(value));
        }
        if (max == 0) {
            throw new IllegalArgumentException("零向量没有方向，无法计算余弦相似度");
        }
        // 极大或极小的向量先按正数缩放，避免平方溢出或下溢，方向保持不变。
        return max > 1e140 || max < 1e-140 ? max : 1.0;
    }
}
