package com.example.findDuplicates

import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.provider.DocumentsContract

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

    // Opens the system folder picker
    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let { processFolder(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.tv_status)
        val btnPick = findViewById<Button>(R.id.btn_pick_folder)

        btnPick.setOnClickListener {
            folderPickerLauncher.launch(null)
        }
    }

    private fun processFolder(treeUri: Uri) {
        // 1. Get the directory chosen by the user (e.g., DCIM/Camera)
        val rootDoc = DocumentFile.fromTreeUri(this, treeUri) ?: return
        val contentResolver = this.contentResolver

        lifecycleScope.launch(Dispatchers.IO) {
            updateStatus("Scanning for duplicates...")

            val files = rootDoc.listFiles()
            val sizeMap = HashMap<Long, MutableList<DocumentFile>>()
            var moveCount = 0

            // Group files by size
            files.forEach { file ->
                if (file.isFile && file.name != "temp") { // Ignore the temp folder itself
                    val size = file.length()
                    if (!sizeMap.containsKey(size)) sizeMap[size] = mutableListOf()
                    sizeMap[size]?.add(file)
                }
            }

            // 2. Find or Create the 'temp' folder in the current directory
            var tempDir = rootDoc.findFile("temp")
            if (tempDir == null || !tempDir.isDirectory) {
                tempDir = rootDoc.createDirectory("temp")
            }

            if (tempDir == null) {
                updateStatus("Error: Could not create 'temp' folder.")
                return@launch
            }

            // 3. Move duplicates
            sizeMap.forEach { (_, fileList) ->
                if (fileList.size > 1) {
                    // Keep the first file (index 0), move the rest (index 1+)
                    for (i in 1 until fileList.size) {
                        val duplicateFile = fileList[i]

                        try {
                            // Use the official moveDocument API for Scoped Storage
                            DocumentsContract.moveDocument(
                                contentResolver,
                                duplicateFile.uri,      // The file to move
                                rootDoc.uri,            // Source folder (DCIM)
                                tempDir.uri             // Target folder (temp)
                            )
                            moveCount++
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                }
            }

            updateStatus("Done! Kept original, moved $moveCount duplicates to 'temp'.")
        }
    }

    private suspend fun updateStatus(message: String) {
        withContext(Dispatchers.Main) {
            statusText.text = message
        }
    }
}