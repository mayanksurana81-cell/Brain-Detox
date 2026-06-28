package com.example.braindetox.domain

import com.example.braindetox.domain.model.Difficulty
import kotlin.random.Random

data class MathProblem(
    val expression: String,
    val answer: Int
)

object MathProblemGenerator {

    fun generate(difficulty: Difficulty): MathProblem = when (difficulty) {
        Difficulty.EASY -> generateEasy()
        Difficulty.MEDIUM -> generateMedium()
        Difficulty.HARD -> generateHard()
    }

    fun generateBatch(difficulty: Difficulty, count: Int): List<MathProblem> =
        List(count) { generate(difficulty) }

    private fun generateEasy(): MathProblem {
        val a = Random.nextInt(1, 10)
        val b = Random.nextInt(1, 10)
        return when (Random.nextInt(3)) {
            0 -> MathProblem("$a + $b = ?", a + b)
            1 -> {
                val left = maxOf(a, b)
                val right = minOf(a, b)
                MathProblem("$left - $right = ?", left - right)
            }
            else -> MathProblem("$a × $b = ?", a * b)
        }
    }

    private fun generateMedium(): MathProblem {
        val a = Random.nextInt(10, 100)
        val b = Random.nextInt(10, 100)
        return when (Random.nextInt(3)) {
            0 -> MathProblem("$a + $b = ?", a + b)
            1 -> {
                val left = maxOf(a, b)
                val right = minOf(a, b)
                MathProblem("$left - $right = ?", left - right)
            }
            else -> {
                val x = Random.nextInt(2, 13)
                val y = Random.nextInt(2, 13)
                MathProblem("$x × $y = ?", x * y)
            }
        }
    }

    private fun generateHard(): MathProblem {
        val a = Random.nextInt(5, 20)
        val b = Random.nextInt(2, 10)
        val c = Random.nextInt(1, 15)
        val result = a * b - c
        return MathProblem("$a × $b - $c = ?", result)
    }
}
