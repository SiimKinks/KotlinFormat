package com.siimkinks.kotlinformat

private val whitespace = Regex("\\s+")

internal fun String.collapseWhitespace() = split(whitespace).joinToString(" ")
