val prefixes = listOf(0XFF, 0xff, 0XAbCd_Ef01, 0B1010, 0b1010, 1_000_000)

val integerSuffixes = listOf(1L, 0XFFL, 1U, 1u, 1UL, 1uL, 0XFFUL, 0B1U, 0b1_0uL)

val floats = listOf(1.0F, 1.0f, 1F, 1E10, 1e10, 1.5E-3F, 2.5E+3, .5F, .5E2, 1_0.0_1E1_0F, 3.14)

val templates = "${0XFF} ${1.0E5F} $prefixes ${0B1U}"

val lookalikes = "0XFF 1.0F 1E5 1U"

val raw = """0XFF ${0X10}"""

// 0XFF, 1.0F and 1E5 in a comment
val x1F = 1

/** 0XFF and 1E5F in KDoc. */
val e1U = x1F + 0X1

val calls = 0XFF.toString() + 1E5.toInt()
