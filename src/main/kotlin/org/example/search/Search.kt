package org.example.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile

/**
 * Searches for text occurrences in files within a directory concurrently.
 *
 * @param stringToSearch The non-empty string to search for.
 * @param directory The path to the directory to search within.
 * @return A Flow that emits an [Occurrence] for each match found.
 *         Returns an empty flow if the directory does not exist, is not a directory,
 *         or if the string to search is empty.
 */
fun searchForTextOccurrences(
    stringToSearch: String,
    directory: Path
): Flow<Occurrence> {
    if (stringToSearch.isEmpty() || !directory.isDirectory()) {
        return emptyFlow()
    }

    return channelFlow {
        try {
            Files.walk(directory)
                .use { stream ->
                    val iterator = stream.iterator()
                    while (iterator.hasNext()) {
                        ensureActive()
                        try {
                            val file = iterator.next()

                            if (file.isRegularFile()) {
                                launch {
                                    findOccurrencesInFile(file, stringToSearch)
                                        .collect { send(it) }

                                }
                            }
                        } catch (_: Exception) {
                            continue
                        }
                    }
                }
        } catch (_: Exception) {
            // Ignore exceptions during directory traversal
        }
    }.flowOn(Dispatchers.IO)
}

/**
 * Finds occurrences of a substring within a file and emits them as a Flow.
 *
 * @param file The path to the file to search within.
 * @param stringToSearch The substring to search for.
 * @return A Flow that emits an [Occurrence] for each match found in the file.
 */
private fun findOccurrencesInFile(file: Path, stringToSearch: String): Flow<Occurrence> = flow {
    if (!file.toFile().canRead()) return@flow
    if (Files.probeContentType(file)?.startsWith("text") != true) return@flow

    try {
        file.toFile().useLines { lines ->
            lines.forEachIndexed { lineIndex, lineContent ->
                yield()
                findOccurrencesInLine(lineContent, stringToSearch).forEach { offset ->
                    emit(
                        OccurrenceImpl(
                            file = file,
                            line = lineIndex + 1,
                            offset = offset + 1
                        )
                    )
                }
            }
        }
    } catch (_: Exception) {
        // Ignore unreadable files
    }
}.flowOn(Dispatchers.IO)

/**
 * Finds all occurrences of a substring within a line and returns their starting indices.
 *
 * @param line The line of text to search within.
 * @param stringToSearch The substring to search for.
 * @return An array of starting indices where the substring occurs in the line.
 */
private fun findOccurrencesInLine(line: String, stringToSearch: String): IntArray {
    val indices = mutableListOf<Int>()
    var index = line.indexOf(stringToSearch)
    while (index != -1) {
        indices.add(index)
        index = line.indexOf(stringToSearch, index + 1)
    }
    return indices.toIntArray()
}