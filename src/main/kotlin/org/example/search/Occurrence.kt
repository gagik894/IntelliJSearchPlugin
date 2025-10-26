package org.example.search

import java.nio.file.Path

/*
* Interface representing a text occurrence in a file
* @property file The path to the file where the occurrence was found.
* @property line The line number of the occurrence (1-based).
* @property offset The character offset within the line (1-based).
* @property text A formatted string representation of the occurrence.
*/
interface Occurrence {
    val file: Path
    val line: Int
    val offset: Int
    val text: String
}

/* Implementation of the Occurrence interface */
data class OccurrenceImpl(
    override val file: Path,
    override val line: Int,
    override val offset: Int
) : Occurrence {
    override val text: String
        get() = "${file.fileName}:$line:$offset"
}