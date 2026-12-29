package com.learningqa.vector;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VectorMathTest {
    private static final double EPSILON = 1e-12;

    @Test
    void sameDirection() {
        double[] a = {1, 2, 3};
        double[] b = {2, 4, 6};
        double score = VectorMath.cosineSimilarity(a, b);
        assertEquals(1.0, score, EPSILON);
    }

    @Test
    void comparesDirections() {
        double[] a = {1, 0};
        assertEquals(0, VectorMath.cosineSimilarity(a, new double[]{0, 1}), EPSILON);
        assertEquals(-1, VectorMath.cosineSimilarity(a, new double[]{-2, 0}), EPSILON);
        assertEquals(0.6, VectorMath.cosineSimilarity(a, new double[]{3, 4}), EPSILON);
    }

    @Test
    void rejectsDifferentDimensionsInEitherOrder() {
        double[] a = {1, 2, 3};
        double[] b = {1, 2};
        assertThrows(IllegalArgumentException.class, () -> VectorMath.cosineSimilarity(a, b));
        assertThrows(IllegalArgumentException.class, () -> VectorMath.cosineSimilarity(b, a));
    }

    @Test
    void rejectsInvalidVectors() {
        double[] valid = {1, 2, 3};
        double[][] invalid = {null, {0, 0, 0}, {Double.NaN, 1, 2}, {1, 2, Double.POSITIVE_INFINITY}};
        for (double[] v : invalid) {
            assertThrows(IllegalArgumentException.class, () -> VectorMath.cosineSimilarity(v, valid));
            assertThrows(IllegalArgumentException.class, () -> VectorMath.cosineSimilarity(valid, v));
        }
        assertThrows(IllegalArgumentException.class,
                () -> VectorMath.cosineSimilarity(new double[0], new double[0]));
    }

    @Test
    void handlesExtremeMagnitudes() {
        double[] a = {Double.MAX_VALUE, 0};
        double[] b = {Double.MIN_VALUE, 0};
        assertEquals(1, VectorMath.cosineSimilarity(a, b), EPSILON);
    }
}
