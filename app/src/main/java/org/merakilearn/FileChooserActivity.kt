package org.merakilearn

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.koin.android.ext.android.inject
import org.merakilearn.core.navigator.MerakiNavigator
import java.io.File
import org.navgurukul.commonui.platform.setupEdgeToEdge
import java.io.FileOutputStream
import java.io.OutputStreamWriter


class FileChooserActivity : AppCompatActivity() {


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_file_chooser)
        setupEdgeToEdge()

        val progressBar: ProgressBar = findViewById(R.id.progressBar3)
        progressBar.visibility = View.VISIBLE

        val intent = intent
        val action = intent.action
        val uri: Uri? = intent.data
        val file: File?
        val navigator: MerakiNavigator by inject()

        if (action?.compareTo(Intent.ACTION_VIEW) == 0) {
            val scheme = intent.scheme
            if (scheme != null) {
                when {
                    scheme.compareTo(ContentResolver.SCHEME_CONTENT) == 0 -> {

                        file = fileFromContentUri(this, uri!!)

                        if (file.name.endsWith("py")) {
                            navigator.openPlaygroundWithFileContent(this, file)
                            finish()
                        }
                        else {
                            Toast.makeText(this,
                                "Currently, we only support python files",
                                Toast.LENGTH_SHORT).show()
                            finish()
                            onBackPressed()
                        }
                    }
                    scheme.compareTo(ContentResolver.SCHEME_FILE) == 0 -> {

                        file = File(uri!!.path!!)

                        if (file.name.endsWith("py")) {
                            navigator.openPlaygroundWithFileContent(this, file)
                            finish()
                        }
                        else {
                            Toast.makeText(this,
                                "Currently, we only support python files",
                                Toast.LENGTH_SHORT).show()
                            finish()
                            onBackPressed()
                        }
                    }
                    scheme.compareTo("ftp") == 0 -> {
                        // TODO Import from FTP!
                    }
                }
            }
        }
    }

    @SuppressLint("Recycle")
    private fun fileFromContentUri(context: Context, contentUri: Uri): File {

        val fileExtension = getFileExtension(context, contentUri)
        val fileName = getNameFromContentUri(context, contentUri)
        val tempFileExtension = when (fileExtension) {
            "py" -> {
                ".py"
            }
            else -> {
                getExtensionFromName(fileName)
            }
        }

        val finalFileName = fileName.substringBeforeLast(".") + tempFileExtension
        val tempFile = File(context.getExternalFilesDir(null), finalFileName)

        when (tempFileExtension) {
            ".py" -> {
                try {
                    tempFile.createNewFile()
                    val inputStream = context.contentResolver.openInputStream(contentUri)
                    val fileOutputStream = FileOutputStream(tempFile)
                    val outputStreamWriter = OutputStreamWriter(fileOutputStream)
                    val string = inputStream!!.reader().readText()
                    outputStreamWriter.write(string)
                    outputStreamWriter.close()
                }
                catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        return tempFile
    }

    // A shared file's name comes from the file provider; no permission is needed to read it.
    private fun getNameFromContentUri(context: Context, contentUri: Uri): String {
        return try {
            context.contentResolver.query(contentUri, null, null, null, null)?.use {
                val nameColumnIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (it.moveToFirst() && nameColumnIndex != -1) it.getString(nameColumnIndex).orEmpty() else ""
            } ?: ""
        } catch (e: RuntimeException) {
            e.printStackTrace()
            ""
        }
    }


    private fun getFileExtension(context: Context, contentUri: Uri): String? {
        val fileType: String? = context.contentResolver.getType(contentUri)
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(fileType)
    }

    private fun getExtensionFromName(fileName: String): String {
        val lastDotIndex = fileName.lastIndexOf(".")

        return if (lastDotIndex != -1 && lastDotIndex < fileName.length - 1) {
            fileName.substring(lastDotIndex + 1)
        } else {
            "IllegalArgumentException(\"Invalid file name: $fileName\")"
        }
    }


}