package com.example

import com.example.other.Thing as Any

fun <T : Any?> imported() {}

fun <T : kotlin.Any?> qualified() {}
