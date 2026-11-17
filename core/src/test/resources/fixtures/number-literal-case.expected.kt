val prefixes = listOf(0xFF, 0xff, 0xAbCd_Ef01, 0b1010, 0b1010, 1_000_000)

val integerSuffixes = listOf(1L, 0xFFL, 1u, 1u, 1uL, 1uL, 0xFFuL, 0b1u, 0b1_0uL)

val floats = listOf(
  1.0f,
  1.0f,
  1f,
  1e10,
  1e10,
  1.5e-3f,
  2.5e+3,
  .5f,
  .5e2,
  1_0.0_1e1_0f,
  3.14
)

val templates = "${0xFF} ${1.0e5f} $prefixes ${0b1u}"

val lookalikes = "0XFF 1.0F 1E5 1U"

val raw = """0XFF ${0x10}"""

// 0XFF, 1.0F and 1E5 in a comment
val x1F = 1

/** 0XFF and 1E5F in KDoc. */
val e1U = x1F + 0x1

val calls = 0xFF.toString() + 1e5.toInt()
