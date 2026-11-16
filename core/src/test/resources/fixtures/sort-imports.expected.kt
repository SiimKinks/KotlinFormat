package com.example

import com.example.a.First
import com.example.b.Second
import javafx.scene.Node
import kotlinx.coroutines.Job
import java.io.File
import java.util.*
import javax.inject.Inject
import kotlin.math.max
import org.example.Third as Renamed

fun main(
  @Inject file: File,
  job: Job,
  node: Node
) = First(Second(max(1, 2), Renamed(), UUID.randomUUID()))
