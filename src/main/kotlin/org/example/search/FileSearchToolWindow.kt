package org.example.search

import com.intellij.openapi.wm.ToolWindow
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.cancellable
import kotlinx.coroutines.swing.Swing
import java.awt.BorderLayout
import java.awt.Dimension
import java.nio.file.InvalidPathException
import java.nio.file.Paths
import javax.swing.*
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

class FileSearchToolWindow(toolWindow: ToolWindow) {

    private val scope = CoroutineScope(Dispatchers.Swing + SupervisorJob())
    private var searchJob: Job? = null

    // UI Components
    private val directoryPathField = JTextField(System.getProperty("user.home"))
    private val browseButton = JButton("Browse...")
    private val searchStringField = JTextField()
    private val startCancelButton = JButton("Search").apply {
        isEnabled = false
    }

    private val progressBar = JProgressBar().apply {
        isIndeterminate = false
        isVisible = false
    }
    private val statusLabel = JLabel("Ready")
    private val resultsModel = DefaultListModel<String>()
    private val resultsList = JBList(resultsModel).apply {
        visibleRowCount = 15
        fixedCellWidth = 800
    }

    // Main content panel of the tool window.
    val content: JComponent = JPanel(BorderLayout(8, 8)).apply {
        border = BorderFactory.createEmptyBorder(8, 8, 8, 8)
        preferredSize = Dimension(800, 500)

        add(JBScrollPane(resultsList), BorderLayout.CENTER)
        add(createBottomPanel(), BorderLayout.SOUTH)
    }

    // Bottom panel containing input fields and controls.
    private fun createBottomPanel(): JPanel {
        val panel = JPanel()
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)

        val pathPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            add(JLabel("Directory:"))
            add(Box.createHorizontalStrut(8))
            add(directoryPathField)
            add(Box.createHorizontalStrut(8))
            add(browseButton)
        }

        val searchPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            add(JLabel("Search:"))
            add(Box.createHorizontalStrut(8))
            add(searchStringField)
            add(Box.createHorizontalStrut(8))
            add(startCancelButton)
        }

        val statusPanel = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            border = BorderFactory.createEmptyBorder(8, 0, 8, 0)
            add(progressBar)
            add(Box.createHorizontalStrut(8))
            add(statusLabel)
        }

        panel.add(statusPanel)
        panel.add(pathPanel)
        panel.add(Box.createVerticalStrut(8))
        panel.add(searchPanel)
        panel.add(Box.createVerticalStrut(8))

        directoryPathField.toolTipText = "Path to the project or folder to search"
        searchStringField.toolTipText = "Text to search for (e.g. println )"

        return panel
    }

    private val textChangeListener = object : DocumentListener {
        override fun insertUpdate(e: DocumentEvent?) = onTextChange()
        override fun removeUpdate(e: DocumentEvent?) = onTextChange()
        override fun changedUpdate(e: DocumentEvent?) = onTextChange()
    }

    init {
        browseButton.addActionListener { openDirectoryChooser() }
        startCancelButton.addActionListener {
            if (searchJob?.isActive == true) {
                searchJob?.cancel()
            } else {
                startSearch()
            }
        }

        searchStringField.document.addDocumentListener(textChangeListener)
        directoryPathField.document.addDocumentListener(textChangeListener)

        onTextChange() // Set initial button state
    }

    /** Enables the search button only if both input fields are non-blank. */
    private fun onTextChange() {
        startCancelButton.isEnabled = searchStringField.text.isNotBlank() && directoryPathField.text.isNotBlank()
    }

    /** Opens a file chooser dialog to select a directory. */
    private fun openDirectoryChooser() {
        val chooser = JFileChooser(directoryPathField.text).apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = "Select Directory to Search"
        }
        if (chooser.showOpenDialog(content) == JFileChooser.APPROVE_OPTION) {
            directoryPathField.text = chooser.selectedFile.absolutePath
        }
    }

    /**
     * Initiates the file search process.
     * It cancels any ongoing search, validates inputs, and launches a new coroutine.
     */
    private fun startSearch() {
        searchJob?.cancel()

        val directoryPath = directoryPathField.text
        val searchString = searchStringField.text

        if (!validateInputs(directoryPath, searchString)) return

        val directory = parseDirectory(directoryPath) ?: return

        resultsModel.clear()
        updateUISearchStarted()

        searchJob = scope.launch {
            try {
                searchForTextOccurrences(searchString, directory)
                    .cancellable()
                    .collect { occurrence ->
                        resultsModel.addElement(occurrence.text)
                        resultsList.ensureIndexIsVisible(resultsModel.size - 1)
                    }
                updateUISearchFinished()
            } catch (e: CancellationException) {
                updateUISearchCancelled()
                throw e
            } catch (e: Exception) {
                updateUISearchError(e)
            } finally {
                updateUISearchEnded()
            }
        }
    }

    /** Validates that input fields are not empty. */
    private fun validateInputs(directoryPath: String, searchString: String): Boolean {
        if (directoryPath.isBlank() || searchString.isBlank()) {
            statusLabel.text = "Directory and search string cannot be empty."
            return false
        }
        return true
    }

    /** Parses the directory path string into a Path object, handling potential errors. */
    private fun parseDirectory(path: String): java.nio.file.Path? {
        return try {
            Paths.get(path)
        } catch (_: InvalidPathException) {
            statusLabel.text = "Invalid directory path."
            null
        }
    }

    // UI State Management Functions

    /** Updates the UI to reflect that a search has started. */
    private fun updateUISearchStarted() {
        statusLabel.text = ""
        progressBar.isIndeterminate = true
        progressBar.isVisible = true
        startCancelButton.text = "Cancel"
    }

    /** Updates the UI when the search completes successfully. */
    private fun updateUISearchFinished() {
        statusLabel.text = "Search finished."
    }

    /** Updates the UI when the search is cancelled by the user. */
    private fun updateUISearchCancelled() {
        statusLabel.text = "Search cancelled."
    }

    /** Updates the UI when an error occurs during the search. */
    private fun updateUISearchError(e: Exception) {
        statusLabel.text = "Error: ${e.message}"
        resultsModel.addElement("Error: ${e.message}")
    }

    /** Resets the UI to its default state after a search ends (for any reason). */
    private fun updateUISearchEnded() {
        progressBar.isIndeterminate = false
        progressBar.isVisible = false
        startCancelButton.text = "Search"
    }
}