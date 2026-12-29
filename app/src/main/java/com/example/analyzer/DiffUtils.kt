package com.example.analyzer

import com.example.data.DiffLine
import com.example.data.DiffLineType

object DiffUtils {
    fun computeLineDiff(original: String, updated: String): List<DiffLine> {
        val oldLines = original.split('\n')
        val newLines = updated.split('\n')

        val m = oldLines.size
        val n = newLines.size

        // Guard very large files with simple line-by-line diff
        if (m * n > 250_000) {
            return buildSimpleDiff(oldLines, newLines)
        }

        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                oldLines[i] == newLines[j] -> {
                    result.add(DiffLine(DiffLineType.UNCHANGED, i + 1, j + 1, oldLines[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
                    j++
                }
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
            j++
        }
        return result
    }

    private fun buildSimpleDiff(oldLines: List<String>, newLines: List<String>): List<DiffLine> {
        val result = mutableListOf<DiffLine>()
        val max = maxOf(oldLines.size, newLines.size)
        for (i in 0 until max) {
            val o = oldLines.getOrNull(i)
            val n = newLines.getOrNull(i)
            if (o == n && o != null) {
                result.add(DiffLine(DiffLineType.UNCHANGED, i + 1, i + 1, o))
            } else {
                if (o != null) result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, o))
                if (n != null) result.add(DiffLine(DiffLineType.ADDED, null, i + 1, n))
            }
        }
        return result
    }
}
