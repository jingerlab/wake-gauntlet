package com.jingerlab.wakegauntlet

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

data class GauntletQuestion(
    val category: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val hint: String
)

object GauntletQuestionBank {

    fun nextQuestion(): GauntletQuestion {
        return when (Random.nextInt(12)) {
            0 -> generateDerivativeQuestion()
            1 -> generateDefiniteIntegralQuestion()
            2 -> generateMatrixDeterminantQuestion()
            3 -> generateBinomialStatsQuestion()
            4 -> generatePoissonStatsQuestion()
            5 -> generateNormalZScoreQuestion()
            6 -> generateTrigIdentityQuestion()
            7 -> generateGeometricSeriesQuestion()
            8 -> generateDifferentialEqQuestion()
            9 -> staticStatsAndMathPool.random()
            10 -> grammarPool.random()
            else -> generalKnowledgePool.random()
        }
    }

    // 1. College Calculus: Polynomial Derivative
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
            category = "College Calculus — Differentiation",
            prompt = "Let f(x) = ${a}x^$n + ${b}x - 7. Evaluate f'($x0).",
            options = choices.map { it.toString() },
            correctIndex = choices.indexOf(ans),
            hint = "Power rule: d/dx(a·xⁿ) = a·n·x^(n−1), and the derivative of a constant (−7) is 0."
        )
    }

    // 2. Integral Calculus: Definite Integral
    private fun generateDefiniteIntegralQuestion(): GauntletQuestion {
        val k = listOf(3, 6, 9, 12).random()
        val upper = Random.nextInt(2, 5)
        val ans = (k / 3) * (upper * upper * upper)
        val choices = listOf(ans, k * upper * upper, (k / 3) * upper * upper, ans + k).distinct().shuffled()
        return GauntletQuestion(
            category = "Integral Calculus",
            prompt = "Evaluate ∫₀^$upper (${k}x²) dx.",
            options = choices.map { it.toString() },
            correctIndex = choices.indexOf(ans),
            hint = "Antiderivative of k·x² is (k/3)·x³. Evaluate at x = $upper and subtract value at x = 0."
        )
    }

    // 3. Linear Algebra: 2x2 Determinant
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
            correctIndex = choices.indexOf(det),
            hint = "For a 2×2 matrix [[a, b], [c, d]], det(A) = (a·d) − (b·c)."
        )
    }

    // 4. Probability & Stats: Binomial Variance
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
            prompt = "If X ~ Binomial(n = $n, p = $p), what is Var(X)?",
            options = choices,
            correctIndex = choices.indexOf(variance.toString()),
            hint = "For a Binomial(n, p) random variable, Mean = n·p and Variance = n·p·(1 − p)."
        )
    }

    // 5. Mathematical Statistics: Poisson Moments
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
            correctIndex = choices.indexOf("Mean = $lambda, Variance = $lambda"),
            hint = "Equidispersion property: in a Poisson(λ) distribution, the mean and variance are both equal to λ."
        )
    }

    // 6. Statistical Inference: Normal Z-Score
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
            correctIndex = choices.indexOf(z),
            hint = "Standardization formula: Z = (x − μ) / σ. Note that σ = √(σ²) = $sigma."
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
            category = "High School Trigonometry",
            prompt = "Which identity equals sin($doubleTheta°)?",
            options = choices,
            correctIndex = choices.indexOf(correct),
            hint = "Double-angle sine identity: sin(2θ) = 2·sin(θ)·cos(θ)."
        )
    }

    // 8. Infinite Geometric Series
    private fun generateGeometricSeriesQuestion(): GauntletQuestion {
        val a = listOf(4, 6, 8, 12).random()
        val denom = listOf(2, 3, 4).random()
        // Sum = a / (1 - 1/denom) = a * denom / (denom - 1)
        val num = a * denom
        val den = denom - 1
        val correct = if (num % den == 0) "${num / den}" else "$num / $den"
        val choices = listOf(
            correct,
            "${a * denom}",
            "$a / $denom",
            "${a + denom}"
        ).distinct().shuffled()
        return GauntletQuestion(
            category = "Sequences & Series",
            prompt = "Find the infinite sum S = $a + $a/$denom + $a/${denom * denom} + ...",
            options = choices,
            correctIndex = choices.indexOf(correct),
            hint = "Infinite geometric series sum with |r| < 1 is S = a / (1 − r), here a = $a and r = 1/$denom."
        )
    }

    // 9. Differential Equations
    private fun generateDifferentialEqQuestion(): GauntletQuestion {
        val k = Random.nextInt(2, 9)
        val correct = "y(x) = C·e^(${k}x)"
        val choices = listOf(
            correct,
            "y(x) = C·e^(-${k}x)",
            "y(x) = C·x^$k",
            "y(x) = ${k}x + C"
        ).shuffled()
        return GauntletQuestion(
            category = "Differential Equations",
            prompt = "What is the general solution to dy/dx = ${k}y?",
            options = choices,
            correctIndex = choices.indexOf(correct),
            hint = "Separate variables: ∫(1/y) dy = ∫$k dx ⇒ ln|y| = ${k}x + C₀."
        )
    }

    // 10. Expanded College Math, Probability & Statistics Formulae
    private val staticStatsAndMathPool = listOf(
        GauntletQuestion(
            "Mathematical Statistics",
            "What is the PDF of an Exponential(λ) distribution for x ≥ 0?",
            listOf("λ · e^(-λx)", "e^(-λx) / λ", "λ² · x · e^(-λx)", "1 - e^(-λx)"),
            0,
            "Integrating the PDF from 0 to ∞ must equal 1; ∫₀^∞ λ·e^(-λx) dx = 1."
        ),
        GauntletQuestion(
            "Econometrics & Regression",
            "In OLS regression Y = Xβ + ε, what is the closed-form estimator β̂?",
            listOf("(X'X)⁻¹ X'Y", "(XX')⁻¹ X'Y", "X'Y (X'X)⁻¹", "(X'Y)⁻¹ X'X"),
            0,
            "Derived from the normal equations X'Xβ̂ = X'Y assuming X has full column rank."
        ),
        GauntletQuestion(
            "Probability Theory",
            "By Bayes' Theorem, P(A | B) equals:",
            listOf("P(B | A)P(A) / P(B)", "P(A | B)P(B) / P(A)", "P(A ∩ B) · P(B)", "P(A) + P(B) - P(A ∪ B)"),
            0,
            "Definition of conditional probability: P(A | B) = P(A ∩ B) / P(B), and P(A ∩ B) = P(B | A)·P(A)."
        ),
        GauntletQuestion(
            "Series & Calculus",
            "What is the Maclaurin series expansion of e^x?",
            listOf("∑ (xⁿ / n!) for n = 0 to ∞", "∑ ((-1)ⁿ xⁿ / n!) for n = 0 to ∞", "∑ (x²ⁿ / (2n)!) for n = 0 to ∞", "∑ (xⁿ / n) for n = 1 to ∞"),
            0,
            "Every derivative of e^x evaluated at x = 0 equals 1 in ∑ f^(n)(0)·xⁿ / n!."
        ),
        GauntletQuestion(
            "Hypothesis Testing",
            "A Type II error (β) occurs when you:",
            listOf("Fail to reject a false null hypothesis H₀", "Reject a true null hypothesis H₀", "Reject a false alternative hypothesis H₁", "Set α > 0.50"),
            0,
            "Type I (α) is a false positive (rejecting true H₀); Type II (β) is a false negative."
        ),
        GauntletQuestion(
            "Distribution Theory",
            "If Z₁, Z₂, ..., Zₖ are i.i.d. N(0, 1), what distribution does ∑ Zᵢ² follow?",
            listOf("Chi-square χ²(k)", "Student's t(k)", "F(k, 1)", "Gamma(k, 1)"),
            0,
            "The sum of squares of k independent standard normal variables defines χ² with k degrees of freedom."
        ),
        GauntletQuestion(
            "Linear Algebra",
            "For any square matrix A, the sum of its eigenvalues equals:",
            listOf("Trace(A)", "Det(A)", "Rank(A)", "Nullity(A)"),
            0,
            "The product of eigenvalues equals Det(A), while their sum equals the sum of diagonal entries."
        ),
        GauntletQuestion(
            "High School Algebra",
            "For ax² + bx + c = 0, the product of the two roots is:",
            listOf("c / a", "-b / a", "-c / a", "b² - 4ac"),
            0,
            "By Vieta's formulas: sum of roots = −b/a and product of roots = c/a."
        ),
        GauntletQuestion(
            "Probability Theory",
            "For any two random variables X and Y, Var(X - Y) equals:",
            listOf("Var(X) + Var(Y) - 2Cov(X, Y)", "Var(X) - Var(Y)", "Var(X) + Var(Y) + 2Cov(X, Y)", "Var(X) - Var(Y) - 2Cov(X, Y)"),
            0,
            "Recall Var(aX + bY) = a²Var(X) + b²Var(Y) + 2ab·Cov(X, Y) with a = 1, b = −1."
        ),
        GauntletQuestion(
            "College Calculus",
            "What is d/dx [ ln(sin x) ]?",
            listOf("cot(x)", "tan(x)", "sec(x)", "-csc(x)"),
            0,
            "Chain rule: (1 / sin x) · d/dx(sin x) = cos(x) / sin(x)."
        ),
        GauntletQuestion(
            "Probability Distributions",
            "Which continuous distribution is the unique continuous memoryless distribution?",
            listOf("Exponential distribution", "Normal distribution", "Uniform distribution", "Beta distribution"),
            0,
            "P(X > s + t | X > s) = P(X > t) holds only for Geometric (discrete) and Exponential (continuous)."
        ),
        GauntletQuestion(
            "Statistical Inference",
            "By the Central Limit Theorem, the sample mean X̄ of n i.i.d. draws has variance:",
            listOf("σ² / n", "σ² · n", "σ / √n", "σ² / n²"),
            0,
            "Standard error of the mean is σ / √n; squaring it gives the variance of X̄."
        ),
        GauntletQuestion(
            "Integration Techniques",
            "According to Integration by Parts, ∫ u dv equals:",
            listOf("u·v - ∫ v du", "u·v + ∫ v du", "u'·v - ∫ u dv", "u·v' + v·u'"),
            0,
            "Rearrange the product rule: d(u·v) = u dv + v du."
        ),
        GauntletQuestion(
            "Combinatorics & Probability",
            "How many ways can you choose k items from n distinct items without order?",
            listOf("n! / [k!(n - k)!]", "n! / (n - k)!", "n^k", "k! / (n - k)!"),
            0,
            "Divide the number of permutations P(n, k) = n!/(n−k)! by k! orderings."
        )
    )

    // 11. Grammar Rules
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
            0,
            "Verbs of demand/insistence ('insisted that') trigger the bare base verb ('be') in the subjunctive mood."
        ),
        GauntletQuestion(
            "English Grammar — Subject-Verb Agreement",
            "Identify the correct verb form: 'Neither the professor nor the students ___ aware of the schedule change.'",
            listOf("were", "was", "is", "has been"),
            0,
            "With 'neither...nor', the verb agrees with the noun closer to it ('students' = plural)."
        ),
        GauntletQuestion(
            "English Grammar — Pronoun Case",
            "Choose the standard formal usage: 'Between you and ___, the proof contains a subtle flaw.'",
            listOf("me", "I", "myself", "mine"),
            0,
            "'Between' is a preposition and requires the objective pronoun case ('me', not 'I')."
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
            0,
            "The subject immediately after the introductory participial phrase must be the person doing the walking ('I')."
        ),
        GauntletQuestion(
            "English Grammar — Fewer vs. Less",
            "Select the proper quantifier: 'This year's dataset contains ___ anomalies than last year's.'",
            listOf("fewer", "less", "lesser", "fewest"),
            0,
            "Use 'fewer' for countable plural nouns ('anomalies') and 'less' for uncountable quantities."
        ),
        GauntletQuestion(
            "English Grammar — Lay vs. Lie",
            "Complete accurately: 'Yesterday afternoon, he ___ down for an hour before studying.'",
            listOf("lay", "laid", "lain", "lied"),
            0,
            "The past tense of intransitive 'to lie' (recline) is 'lay'; 'laid' requires a direct object."
        ),
        GauntletQuestion(
            "English Grammar — Parallelism",
            "Which sentence maintains proper parallel structure?",
            listOf(
                "The algorithm is fast, accurate, and easy to deploy.",
                "The algorithm is fast, accurate, and can be deployed easily.",
                "The algorithm is fast, has accuracy, and easy to deploy.",
                "The algorithm is fast, accurately, and easy to deploy."
            ),
            0,
            "Items in a series should share the same grammatical form—here three adjectives."
        ),
        GauntletQuestion(
            "English Grammar — Who vs. Whom",
            "Select the correct pronoun: 'To ___ should I address the patent application?'",
            listOf("whom", "who", "whose", "which"),
            0,
            "Test with he/him: you address it to 'him', so use the objective form 'whom'."
        )
    )

    // 12. General Knowledge
    private val generalKnowledgePool = listOf(
        GauntletQuestion(
            "General Knowledge — Science",
            "Which layer of Earth's atmosphere contains the majority of the ozone layer?",
            listOf("Stratosphere", "Troposphere", "Mesosphere", "Thermosphere"),
            0,
            "It sits directly above the troposphere, roughly 15 to 35 km above Earth's surface."
        ),
        GauntletQuestion(
            "General Knowledge — Geography",
            "Which strait separates Asia from North America at their closest point?",
            listOf("Bering Strait", "Strait of Malacca", "Strait of Hormuz", "Bosporus Strait"),
            0,
            "Named after explorer Vitus Bering, connecting the Arctic Ocean with the Bering Sea."
        ),
        GauntletQuestion(
            "General Knowledge — Economics",
            "What does a Gini coefficient of 0 represent in an income distribution?",
            listOf("Perfect equality", "Complete inequality", "Zero GDP growth", "Full employment"),
            0,
            "On the Lorenz curve, 0 means every household earns an identical share; 1 means one person holds all income."
        ),
        GauntletQuestion(
            "General Knowledge — Physics",
            "Which law states that the entropy of an isolated system never decreases over time?",
            listOf("Second Law of Thermodynamics", "First Law of Thermodynamics", "Zeroth Law of Thermodynamics", "Hooke's Law"),
            0,
            "The First Law is conservation of energy; this one governs the arrow of time and irreversibility."
        ),
        GauntletQuestion(
            "General Knowledge — History",
            "The Bretton Woods Conference of 1944 led to the creation of which two institutions?",
            listOf("IMF and World Bank", "UN and NATO", "WTO and OECD", "WHO and UNESCO"),
            0,
            "Designed to stabilize post-WWII exchange rates and finance reconstruction."
        ),
        GauntletQuestion(
            "General Knowledge — Computer Science",
            "What is the worst-case time complexity of Binary Search on a sorted array of n elements?",
            listOf("O(log n)", "O(n)", "O(n log n)", "O(1)"),
            0,
            "Each comparison halves the remaining search interval."
        )
    )
}
