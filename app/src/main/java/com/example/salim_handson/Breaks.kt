package com.example.salim_handson

private val blankRun = Regex("\n([^\\S\n]*\n){2,}")

fun String.collapseBreaks(): String = replace(blankRun, "\n\n")
