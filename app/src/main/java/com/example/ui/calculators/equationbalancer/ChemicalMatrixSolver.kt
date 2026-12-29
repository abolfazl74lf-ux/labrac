package com.example.ui.calculators.equationbalancer

import java.math.BigInteger

/**
 * Exact arbitrary-precision rational number for lossless Gaussian-Jordan elimination.
 * Always kept in lowest terms with strictly positive denominator.
 */
internal data class Rational(val num: BigInteger, val den: BigInteger = BigInteger.ONE) : Comparable<Rational> {

    companion object {
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)

        fun of(value: Int): Rational = Rational(BigInteger.valueOf(value.toLong()), BigInteger.ONE)
        fun of(value: Long): Rational = Rational(BigInteger.valueOf(value), BigInteger.ONE)

        fun create(n: BigInteger, d: BigInteger): Rational {
            require(d != BigInteger.ZERO) { "Division by zero in Rational" }
            if (n == BigInteger.ZERO) return ZERO
            val sign = if (d.signum() < 0) BigInteger.valueOf(-1) else BigInteger.ONE
            val numNorm = n.multiply(sign)
            val denNorm = d.abs()
            val g = numNorm.abs().gcd(denNorm)
            return Rational(numNorm.divide(g), denNorm.divide(g))
        }
    }

    val isZero: Boolean get() = num.signum() == 0
    val isPositive: Boolean get() = num.signum() > 0

    operator fun plus(other: Rational): Rational =
        create(num.multiply(other.den).add(other.num.multiply(den)), den.multiply(other.den))

    operator fun minus(other: Rational): Rational =
        create(num.multiply(other.den).subtract(other.num.multiply(den)), den.multiply(other.den))

    operator fun times(other: Rational): Rational =
        create(num.multiply(other.num), den.multiply(other.den))

    operator fun div(other: Rational): Rational =
        create(num.multiply(other.den), den.multiply(other.num))

    operator fun unaryMinus(): Rational = Rational(num.negate(), den)

    override fun compareTo(other: Rational): Int =
        num.multiply(other.den).compareTo(other.num.multiply(den))
}

/**
 * Exact nullspace solver for molecular, ionic, and redox chemical equations.
 * Uses BigInteger rational RREF so there are zero floating-point rounding errors.
 */
object ChemicalMatrixSolver {

    /**
     * Solves A * x = 0 for minimal positive integer stoichiometric coefficients x > 0.
     * Adds a Charge conservation row automatically whenever any species carries a non-zero charge.
     */
    fun solveBalancedCoefficients(
        reactants: List<ParsedSpecies>,
        products: List<ParsedSpecies>
    ): List<Int>? {
        if (reactants.isEmpty() || products.isEmpty()) return null

        val allElements = (reactants.flatMap { it.atomCounts.keys } + products.flatMap { it.atomCounts.keys })
            .distinct()
            .sorted()
        val hasCharge = reactants.any { it.charge != 0 } || products.any { it.charge != 0 }

        val numCols = reactants.size + products.size
        val numRows = allElements.size + if (hasCharge) 1 else 0
        if (numRows == 0 || numCols == 0) return null

        val matrix = Array(numRows) { Array(numCols) { Rational.ZERO } }

        // Element conservation rows: reactants positive, products negative
        for (r in allElements.indices) {
            val elem = allElements[r]
            for (c in reactants.indices) {
                matrix[r][c] = Rational.of(reactants[c].atomCounts[elem] ?: 0)
            }
            for (c in products.indices) {
                matrix[r][reactants.size + c] = Rational.of(-(products[c].atomCounts[elem] ?: 0))
            }
        }

        // Charge conservation row (when any ionic species or electron is present)
        if (hasCharge) {
            val chargeRow = allElements.size
            for (c in reactants.indices) {
                matrix[chargeRow][c] = Rational.of(reactants[c].charge)
            }
            for (c in products.indices) {
                matrix[chargeRow][reactants.size + c] = Rational.of(-products[c].charge)
            }
        }

        return solveNullspace(matrix, numRows, numCols)
    }

    private fun solveNullspace(
        source: Array<Array<Rational>>,
        numRows: Int,
        numCols: Int
    ): List<Int>? {
        val m = Array(numRows) { r -> source[r].copyOf() }
        val pivotCols = mutableListOf<Int>()

        var row = 0
        var lead = 0
        while (row < numRows && lead < numCols) {
            var pivotRow = row
            while (pivotRow < numRows && m[pivotRow][lead].isZero) {
                pivotRow++
            }
            if (pivotRow == numRows) {
                // Entire column below current row is zero: skip column WITHOUT advancing row
                lead++
                continue
            }

            // Swap rows
            if (pivotRow != row) {
                val tmp = m[pivotRow]
                m[pivotRow] = m[row]
                m[row] = tmp
            }

            // Normalize pivot row so pivot entry == 1
            val pivotVal = m[row][lead]
            for (c in lead until numCols) {
                m[row][c] = m[row][c] / pivotVal
            }

            // Eliminate pivot column from all other rows
            for (otherRow in 0 until numRows) {
                if (otherRow != row && !m[otherRow][lead].isZero) {
                    val factor = m[otherRow][lead]
                    for (c in lead until numCols) {
                        m[otherRow][c] = m[otherRow][c] - factor * m[row][c]
                    }
                }
            }

            pivotCols.add(lead)
            row++
            lead++
        }

        val freeCols = (0 until numCols).filter { it !in pivotCols }
        if (freeCols.isEmpty()) return null

        // Fast exact analytical path for 1D nullspace (99% of chemical equations)
        if (freeCols.size == 1) {
            val sol = evaluateNullspace(m, pivotCols, freeCols, numCols, listOf(Rational.ONE))
            return toMinimalPositiveIntegers(sol, source)
        }

        // Multi-free-variable equations: first try setting all free variables = 1,
        // then systematically search small positive integer combinations.
        val allOnes = List(freeCols.size) { Rational.ONE }
        toMinimalPositiveIntegers(evaluateNullspace(m, pivotCols, freeCols, numCols, allOnes), source)?.let {
            return it
        }

        if (freeCols.size <= 3) {
            val maxVal = if (freeCols.size == 2) 12 else 6
            val assignment = IntArray(freeCols.size) { 1 }
            var best: List<Int>? = null
            var bestSum = Int.MAX_VALUE

            fun search(idx: Int) {
                if (idx == freeCols.size) {
                    val ratArgs = assignment.map { Rational.of(it) }
                    val sol = evaluateNullspace(m, pivotCols, freeCols, numCols, ratArgs)
                    val ints = toMinimalPositiveIntegers(sol, source)
                    if (ints != null) {
                        val s = ints.sum()
                        if (s < bestSum) {
                            bestSum = s
                            best = ints
                        }
                    }
                    return
                }
                for (v in 1..maxVal) {
                    assignment[idx] = v
                    search(idx + 1)
                }
            }
            search(0)
            if (best != null) return best
        }

        return null
    }

    private fun evaluateNullspace(
        rref: Array<Array<Rational>>,
        pivotCols: List<Int>,
        freeCols: List<Int>,
        numCols: Int,
        freeValues: List<Rational>
    ): Array<Rational> {
        val sol = Array(numCols) { Rational.ZERO }
        for (i in freeCols.indices) {
            sol[freeCols[i]] = freeValues[i]
        }
        for (r in pivotCols.indices.reversed()) {
            val pCol = pivotCols[r]
            var sum = Rational.ZERO
            for (c in pCol + 1 until numCols) {
                sum += rref[r][c] * sol[c]
            }
            sol[pCol] = -sum
        }
        return sol
    }

    private fun toMinimalPositiveIntegers(
        sol: Array<Rational>,
        originalMatrix: Array<Array<Rational>>
    ): List<Int>? {
        if (sol.any { !it.isPositive }) return null

        // Multiply all entries by LCM of denominators
        var commonLcm = BigInteger.ONE
        for (r in sol) {
            commonLcm = lcm(commonLcm, r.den)
        }

        val bigInts = sol.map { it.num.multiply(commonLcm.divide(it.den)) }
        if (bigInts.any { it.signum() <= 0 }) return null

        // Reduce by GCD of all entries
        val commonGcd = bigInts.reduce { acc, v -> acc.gcd(v) }
        val reduced = bigInts.map { it.divide(commonGcd) }

        // Guard against Int overflow
        val maxInt = BigInteger.valueOf(Int.MAX_VALUE.toLong())
        if (reduced.any { it > maxInt }) return null

        val result = reduced.map { it.toInt() }

        // Final exact verification against original matrix A * x == 0
        for (r in originalMatrix.indices) {
            var sum = Rational.ZERO
            for (c in result.indices) {
                sum += originalMatrix[r][c] * Rational.of(result[c])
            }
            if (!sum.isZero) return null
        }

        return result
    }

    private fun lcm(a: BigInteger, b: BigInteger): BigInteger {
        if (a == BigInteger.ZERO || b == BigInteger.ZERO) return BigInteger.ZERO
        return a.divide(a.gcd(b)).multiply(b).abs()
    }

    internal fun gcd(a: Int, b: Int): Int {
        var x = kotlin.math.abs(a)
        var y = kotlin.math.abs(b)
        while (y != 0) {
            val t = y
            y = x % y
            x = t
        }
        return if (x == 0) 1 else x
    }
}
