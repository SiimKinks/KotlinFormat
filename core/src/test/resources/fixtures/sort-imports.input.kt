package com.example
import kotlin.math.max
import com.example.b.Second
import javax.inject.Inject
import java.util.*
import com.example.a.First
import kotlinx.coroutines.Job
import org.example.Third as Renamed
import java.io.File
import javafx.scene.Node
import com.example.b.Second

fun main(@Inject file: File, job: Job, node: Node) = First(Second(max(1, 2), Renamed(), UUID.randomUUID()))
