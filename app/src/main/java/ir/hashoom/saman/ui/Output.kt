package ir.hashoom.saman.ui

import android.content.Context
import android.content.Intent
import android.print.PrintManager
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.data.Task

val Gold = androidx.compose.ui.graphics.Color(0xFFD4A017)

private fun line(task: Task) = (if (task.completedAt != null) "☑ " else "☐ ") + task.title +
    (task.dueDay?.let { " (${Jalali.format(it)})" } ?: "")

fun shareText(context: Context, title: String, tasks: List<Task>) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, title)
        .putExtra(Intent.EXTRA_TEXT, title + "\n" + tasks.joinToString("\n", transform = ::line))
    context.startActivity(Intent.createChooser(send, "ارسال رونوشت"))
}

/** Kept until the print job has read it. */
private var printing: WebView? = null

fun printTasks(context: Context, title: String, tasks: List<Task>) {
    val body = tasks.joinToString("") { "<p>${TextUtils.htmlEncode(line(it))}</p>" }
    val html = "<html dir='rtl'><body><h2>${TextUtils.htmlEncode(title)}</h2>$body</body></html>"
    val web = WebView(context)
    printing = web
    web.webViewClient = object : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) {
            val manager = context.getSystemService(PrintManager::class.java)
            manager.print(title, view.createPrintDocumentAdapter(title), null)
        }
    }
    web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
}
