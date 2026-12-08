package com.jingerlab.wakegauntlet

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

data class GauntletQuestion(
    val category: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int
)

object GauntletQuestionBank {

    fun nextQuestion(): GauntletQuestion {
        return when (Random.nextInt(10)) {
            0 -> generateDerivativeQuestion()
            1 -> generateDefiniteIntegralQuestion()
            2 -> generateMatrixDeterminantQuestion()
            3 -> generateBinomialStatsQuestion()
            4 -> generatePoissonStatsQuestion()
            5 -> generateNormalZScoreQuestion()
            6 -> generateTrigIdentityQuestion()
            7 -> staticStatsAndMathPool.random()
            8 -> grammarPool.random()
            else -> generalKnowledgePool.random()
        }
    }

    // 1. Calculus: Power & Chain Rule Derivative at a point
    private fun generateDerivativeQuestion(): GauntletQuestion {
        val a = Random.nextInt(2, 7)
        val n = Random.nextInt(2, 5)
        val b = Random.nextInt(1, 9)
        val x0 = Random.nextInt(1, 4)
        val ans = a * n * x0.toDouble().pow(n - 1).toInt() + b
        val choices = listOf(
            ans,
            a * x0.toDouble().pow(n).toInt() + b,
            a * n * x0 + b,
            ans + n
        ).distinct().shuffled()
        return GauntletQuestion(
            category = "College Calculus",
            prompt = "Let f(x) = ${a}x^$n + ${b}x - 7. Evaluate f'($x0).",
            options = choices.map { it.toString() },
            correctIndex = choices.indexOf(ans)
        )
    }

    // 2. Calculus: Definite Integral
    private fun generateDefiniteIntegralQuestion(): GauntletQuestion {
        val k = listOf(3, 6, 9, 12).random()
        val upper = Random.nextInt(2, 5)
        // Integral of k*x^2 dx from 0 to upper = (k/3) * upper^3
        val ans = (k / 3) * (upper * upper * upper)
        val choices = listOf(ans, k * upper * upper, (k / 3) * upper * upper, ans + k).distinct().shuffled()
        return GauntletQuestion(
            category = "Integral Calculus",
            prompt = "Evaluate ∫₀^$upper (${k}x²) dx.",
            options = choices.map { it.toString() },
            correctIndex = choices.indexOf(ans)
        )
    }

    // 3. Linear Algebra: 2x2 Determinant / Trace property
    private fun generateMatrixDeterminantQuestion(): GauntletQuestion {
        val a = Random.nextInt(2, 9)
        val b = Random.nextInt(1, 7)
        val c = Random.nextInt(1, 7)
        val d = Random.nextInt(2, 9)
        val det = a * d - b * c
        val choices = listOf(det, a * d + b * c, a * b - c * d, det + 4).distinct().shuffled()
        return GauntletQuestion(
            category = "Linear Algebra",
            prompt = "Find det(A) for matrix A = [[$a, $b], [$c, $d]].",
            options = choices.map { it.toString() },
            correctIndex = choices.indexOf(det)
        )
    }

    // 4. Probability & Stats: Binomial Variance & Mean
    private fun generateBinomialStatsQuestion(): GauntletQuestion {
        val n = listOf(20, 40, 50, 100).random()
        val p = listOf(0.2, 0.4, 0.5, 0.8).random()
        val variance = ((n * p * (1.0 - p)) * 100).roundToInt() / 100.0
        val mean = ((n * p) * 100).roundToInt() / 100.0
        val choices = listOf(
            variance.toString(),
            mean.toString(),
            ((n * (1.0 - p)) * 100).roundToInt().div(100.0).toString(),
            (variance * 2).toString()
        ).distinct().shuffled()
        return GauntletQuestion(
            category = "Probability & Statistics",
            prompt = "If X ~ Binomial(n = $n, p = $p), what is Var(X) = np(1 - p)?",
            options = choices,
            correctIndex = choices.indexOf(variance.toString())
        )
    }

    // 5. Statistics: Poisson Distribution P(X = 0) or Moments
    private fun generatePoissonStatsQuestion(): GauntletQuestion {
        val lambda = Random.nextInt(2, 12)
        val choices = listOf(
            "Mean = $lambda, Variance = $lambda",
            "Mean = $lambda, Variance = ${lambda * lambda}",
            "Mean = √$lambda, Variance = $lambda",
            "Mean = ${lambda / 2.0}, Variance = $lambda"
        ).shuffled()
        return GauntletQuestion(
            category = "Mathematical Statistics",
            prompt = "For X ~ Poisson(λ = $lambda), state E[X] and Var(X).",
            options = choices,
            correctIndex = choices.indexOf("Mean = $lambda, Variance = $lambda")
        )
    }

    // 6. Statistics: Standardization Z-score
    private fun generateNormalZScoreQuestion(): GauntletQuestion {
        val mu = listOf(50, 60, 100).random()
        val sigma = listOf(4, 5, 10).random()
        val z = listOf(-2, -1, 1, 2, 3).random()
        val x = mu + z * sigma
        val choices = listOf(z, -z, z * sigma, z + 1).distinct().shuffled()
        return GauntletQuestion(
            category = "Statistical Inference",
            prompt = "Given X ~ N(μ = $mu, σ² = ${sigma * sigma}), find the Z-score for x = $x.",
            options = choices.map { it.toString() },
            correctIndex = choices.indexOf(z)
        )
    }

    // 7. High School Trigonometry
    private fun generateTrigIdentityQuestion(): GauntletQuestion {
        val theta = listOf(15, 30, 45, 60).random()
        val doubleTheta = theta * 2
        val correct = "2·sin($theta°)·cos($theta°)"
        val choices = listOf(
            correct,
            "cos²($theta°) + sin²($theta°)",
            "1 - 2·sin²($theta°)",
            "sin($theta°) + cos($theta°)"
        ).shuffled()
        return GauntletQuestion(
            category = "Trigonometry",
            prompt = "Which identity equals sin($doubleTheta°)?",
            options = choices,
            correctIndex = choices.indexOf(correct)
        )
    }

    // 8. Core College Math & Statistics Formulae
    private val staticStatsAndMathPool = listOf(
        GauntletQuestion(
            "Mathematical Statistics",
            "What is the PDF of an Exponential(λ) distribution for x ≥ 0?",
            listOf("λ · e^(-λx)", "e^(-λx) / λ", "λ² · x · e^(-λx)", "1 - e^(-λx)"),
            0
        ),
        GauntletQuestion(
            "Econometrics & Regression",
            "In OLS regression Y = Xβ + ε, what is the closed-form estimator β̂?",
            listOf("(X'X)⁻¹ X'Y", "(XX')⁻¹ X'Y", "X'Y (X'X)⁻¹", "(X'Y)⁻¹ X'X"),
            0
        ),
        GauntletQuestion(
            "Probability Theory",
            "By Bayes' Theorem, P(A | B) equals:",
            listOf("P(B | A)P(A) / P(B)", "P(A | B)P(B) / P(A)", "P(A ∩ B) · P(B)", "P(A) + P(B) - P(A ∪ B)"),
            0
        ),
        GauntletQuestion(
            "Series & Calculus",
            "What is the Maclaurin series expansion of e^x?",
            listOf("∑ (xⁿ / n!) for n = 0 to ∞", "∑ ((-1)ⁿ xⁿ / n!) for n = 0 to ∞", "∑ (x²ⁿ / (2n)!) for n = 0 to ∞", "∑ (xⁿ / n) for n = 1 to ∞"),
            0
        ),
        GauntletQuestion(
            "Hypothesis Testing",
            "A Type II error (β) occurs when you:",
            listOf("Fail to reject a false null hypothesis H₀", "Reject a true null hypothesis H₀", "Reject a false alternative hypothesis H₁", "Set α > 0.50"),
            0
        ),
        GauntletQuestion(
            "Distribution Theory",
            "If Z₁, Z₂, ..., Zₖ are i.i.d. N(0, 1), what distribution does ∑ Zᵢ² follow?",
            listOf("Chi-square χ²(k)", "Student's t(k)", "F(k, 1)", "Gamma(k, 1)"),
            0
        ),
        GauntletQuestion(
            "Linear Algebra",
            "For any square matrix A, the sum of its eigenvalues equals:",
            listOf("Trace(A)", "Det(A)", "Rank(A)", "Nullity(A)"),
            0
        ),
        GauntletQuestion(
            "High School Algebra",
            "For ax² + bx + c = 0, the product of the two roots is:",
            listOf("c / a", "-b / a", "-c / a", "b² - 4ac"),
            0
        ),
        GauntletQuestion(
            "Probability",
            "For any two random variables X and Y, Var(X - Y) equals:",
            listOf("Var(X) + Var(Y) - 2Cov(X, Y)", "Var(X) - Var(Y)", "Var(X) + Var(Y) + 2Cov(X, Y)", "Var(X) - Var(Y) - 2Cov(X, Y)"),
            0
        ),
        GauntletQuestion(
            "Calculus",
            "What is d/dx [ ln(sin x) ]?",
            listOf("cot(x)", "tan(x)", "sec(x)", "-csc(x)"),
            0
        )
    )

    // 9. Grammar Rules
    private val grammarPool = listOf(
        GauntletQuestion(
            "English Grammar — Subjunctive Mood",
            "Select the grammatically correct sentence:",
            listOf(
                "The committee insisted that the report be submitted by Friday.",
                "The committee insisted that the report is submitted by Friday.",
                "The committee insisted that the report was submit by Friday.",
                "The committee insisted that the report being submitted by Friday."
            ),
            0
        ),
        GauntletQuestion(
            "English Grammar — Subject-Verb Agreement",
            "Identify the correct verb form: 'Neither the professor nor the students ___ aware of the schedule change.'",
            listOf("were", "was", "is", "has been"),
            0
        ),
        GauntletQuestion(
            "English Grammar — Pronoun Case",
            "Choose the standard formal usage: 'Between you and ___, the proof contains a subtle flaw.'",
            listOf("me", "I", "myself", "mine"),
            0
        ),
        GauntletQuestion(
            "English Grammar — Dangling Modifiers",
            "Which sentence avoids a dangling modifier?",
            listOf(
                "Walking across the campus, I noticed the library lights were still on.",
                "Walking across the campus, the library lights were still on.",
                "Walking across the campus, it was noticed that the lights were on.",
                "Having walked across the campus, the building appeared dark."
            ),
            0
        ),
        GauntletQuestion(
            "English Grammar — Fewer vs. Less",
            "Select the proper quantifier: 'This year's dataset contains ___ anomalies than last year's.'",
            listOf("fewer", "less", "lesser", "fewest"),
            0
        ),
        GauntletQuestion(
            "English Grammar — Lay vs. Lie",
            "Complete accurately: 'Yesterday afternoon, he ___ down for an hour before studying.'",
            listOf("lay", "laid", "lain", "lied"),
            0
        )
    )

    // 10. General Knowledge
    private val generalKnowledgePool = listOf(
        GauntletQuestion(
            "General Knowledge — Science",
            "Which layer of Earth's atmosphere contains the majority of the ozone layer?",
            listOf("Stratosphere", "Troposphere", "Mesosphere", "Thermosphere"),
            0
        ),
        GauntletQuestion(
            "General Knowledge — Geography",
            "Which strait separates Asia from North America at their closest point?",
            listOf("Bering Strait", "Strait of Malacca", "Strait of Hormuz", "Bosporus Strait"),
            0
        ),
        GauntletQuestion(
            "General Knowledge — Economics",
            "What does a Gini coefficient of 0 represent in an income distribution?",
            listOf("Perfect equality", "Complete inequality", "Zero GDP growth", "Full employment"),
            0
        ),
        GauntletQuestion(
            "General Knowledge — Physics",
            "Which law states that the entropy of an isolated system never decreases over time?",
            listOf("Second Law of Thermodynamics", "First Law of Thermodynamics", "Zeroth Law of Thermodynamics", "Hooke's Law"),
            0
        ),
        GauntletQuestion(
            "General Knowledge — History",
            "The Bretton Woods Conference of 1944 led to the creation of which two institutions?",
            listOf("IMF and World Bank", "UN and NATO", "WTO and OECD", "WHO and UNESCO"),
            0
        )
    )
}
