package id.pendape.cbt

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

val Orange = Color(0xFFF97316)
val DeepOrange = Color(0xFFEA580C)
val Soft = Color(0xFFFFF1E6)

@OptIn(ExperimentalTextApi::class)
val Jakarta = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(800)))
)

data class Exam(val mapel: String, val kelas: String, val durasi: Int, val token: String, val kunci: String, val pdf: ByteArray)
data class Hasil(val nama: String, val kelas: String, val mapel: String, val skor: Int, val benar: Int, val salah: Int, val waktu: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE) // anti screenshot
        setContent { Theme { App(this) } }
    }
    fun lock() { try { startLockTask() } catch (_: Exception) {} }
    fun unlock() { try { stopLockTask() } catch (_: Exception) {} }
}

@Composable
fun Theme(content: @Composable () -> Unit) {
    val d = Typography()
    fun s(t: androidx.compose.ui.text.TextStyle, size: Int) = t.copy(fontFamily = Jakarta, fontSize = size.sp, lineHeight = (size + 8).sp)
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Orange, onPrimary = Color.White, secondary = DeepOrange, background = Color.White),
        typography = d.copy(
            bodyLarge = s(d.bodyLarge, 18), bodyMedium = s(d.bodyMedium, 17), titleLarge = s(d.titleLarge, 24),
            headlineMedium = s(d.headlineMedium, 28), labelLarge = s(d.labelLarge, 18), bodySmall = s(d.bodySmall, 15)
        ), content = content
    )
}

fun parseExam(ctx: Context, uri: Uri): Exam? = try {
    val t = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
    val o = JSONObject(t)
    Exam(o.getString("mapel"), o.getString("kelas"), o.getInt("durasi"), o.getString("token"),
        o.getString("kunci").uppercase(), Base64.decode(o.getString("pdf"), Base64.DEFAULT))
} catch (e: Exception) { null }

fun saveHasil(ctx: Context, h: Hasil) {
    val p = ctx.getSharedPreferences("riwayat", 0)
    val a = JSONArray(p.getString("d", "[]"))
    a.put(JSONObject().put("nama", h.nama).put("kelas", h.kelas).put("mapel", h.mapel).put("skor", h.skor)
        .put("benar", h.benar).put("salah", h.salah).put("waktu", h.waktu))
    p.edit().putString("d", a.toString()).apply()
}

fun loadHasil(ctx: Context): List<Hasil> {
    val a = JSONArray(ctx.getSharedPreferences("riwayat", 0).getString("d", "[]"))
    return (a.length() - 1 downTo 0).map { val o = a.getJSONObject(it)
        Hasil(o.getString("nama"), o.getString("kelas"), o.getString("mapel"), o.getInt("skor"), o.getInt("benar"), o.getInt("salah"), o.getString("waktu")) }
}

@Composable
fun App(act: MainActivity) {
    var screen by remember { mutableStateOf("splash") }
    var exam by remember { mutableStateOf<Exam?>(null) }
    var nama by remember { mutableStateOf("") }
    var kelas by remember { mutableStateOf("") }
    var hasil by remember { mutableStateOf<Hasil?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            val e = parseExam(act, u)
            if (e == null) Toast.makeText(act, "File ujian tidak valid", Toast.LENGTH_LONG).show()
            else { exam = e; screen = "info" }
        }
    }
    when (screen) {
        "splash" -> Splash { screen = "home" }
        "home" -> Home(onPilih = { picker.launch(arrayOf("*/*")) }, onRiwayat = { screen = "riwayat" }, onGuru = { screen = "pin" })
        "info" -> Info(exam!!, onBack = { screen = "home" }) { n, k -> nama = n; kelas = k; act.lock(); screen = "ujian" }
        "ujian" -> ExamScreen(exam!!, nama, kelas) { jawab ->
            val e = exam!!
            val b = e.kunci.indices.count { jawab.getOrNull(it) == e.kunci[it] }
            val h = Hasil(nama, kelas, e.mapel, b * 100 / e.kunci.length, b, e.kunci.length - b,
                SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id")).format(Date()))
            saveHasil(act, h); hasil = h; act.unlock(); screen = "hasil"
        }
        "hasil" -> Hasil(hasil!!) { screen = "home" }
        "riwayat" -> Riwayat { screen = "home" }
        "pin" -> Pin(onBack = { screen = "home" }) { screen = "guru" }
        "guru" -> Guru { screen = "home" }
    }
}

@Composable
fun Splash(next: () -> Unit) {
    LaunchedEffect(Unit) { delay(2500); next() }
    Column(Modifier.fillMaxSize().background(Orange).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text("PENDAPE", fontFamily = Jakarta, fontWeight = FontWeight.Bold, fontSize = 52.sp, color = Color.White)
        Text("Penilaian Digital Peserta Didik", fontFamily = Jakarta, fontSize = 20.sp, color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        Text("Dikembangkan oleh Niko EA, M.Pd.", fontFamily = Jakarta, fontSize = 16.sp, color = Color.White, modifier = Modifier.navigationBarsPadding())
    }
}

@Composable
fun BigBtn(t: String, modifier: Modifier = Modifier.fillMaxWidth(), outline: Boolean = false, onClick: () -> Unit) {
    val m = modifier.height(56.dp)
    if (outline) OutlinedButton(onClick, m, shape = RoundedCornerShape(16.dp)) { Text(t, fontWeight = FontWeight.SemiBold) }
    else Button(onClick, m, shape = RoundedCornerShape(16.dp)) { Text(t, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(Orange).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) Text("←  ", color = Color.White, fontSize = 26.sp, modifier = Modifier.clickable { onBack() })
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
fun Home(onPilih: () -> Unit, onRiwayat: () -> Unit, onGuru: () -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.clip(RoundedCornerShape(28.dp)).background(Soft).padding(24.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Selamat Datang di", style = MaterialTheme.typography.bodyLarge)
                Text("PENDAPE", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Orange, fontFamily = Jakarta)
                Spacer(Modifier.height(8.dp))
                Text("Tetap semangat mengikuti ujian hari ini dan utamakan kejujuran.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.height(32.dp))
        BigBtn("Pilih Ujian", onClick = onPilih)
        Spacer(Modifier.height(12.dp))
        BigBtn("Riwayat Ujian", outline = true, onClick = onRiwayat)
        Spacer(Modifier.weight(1f))
        Text("Menu Guru", color = DeepOrange, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onGuru() }.padding(12.dp))
    }
}

@Composable
fun Info(e: Exam, onBack: () -> Unit, onStart: (String, String) -> Unit) {
    var token by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(false) }
    var nama by remember { mutableStateOf("") }
    var kelas by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    Page("Informasi Ujian", onBack) {
        Card(colors = CardDefaults.cardColors(containerColor = Soft), shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ujian anda hari ini adalah :", fontWeight = FontWeight.Bold)
                Text("Mapel : ${e.mapel}"); Text("Kelas : ${e.kelas}"); Text("Durasi : ${e.durasi} menit")
            }
        }
        if (!ok) {
            OutlinedTextField(token, { token = it }, label = { Text("Masukkan Token") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            BigBtn("Verifikasi Token") {
                if (token.trim().equals(e.token, true)) ok = true else Toast.makeText(ctx, "Token salah", Toast.LENGTH_SHORT).show()
            }
        } else {
            OutlinedTextField(nama, { nama = it }, label = { Text("Nama Siswa") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(kelas, { kelas = it }, label = { Text("Kelas") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            BigBtn("Mulai Ujian") { if (nama.isBlank() || kelas.isBlank()) Toast.makeText(ctx, "Lengkapi nama & kelas", Toast.LENGTH_SHORT).show() else onStart(nama.trim(), kelas.trim()) }
        }
    }
}

@Composable
fun PdfView(bytes: ByteArray, modifier: Modifier) {
    val ctx = LocalContext.current
    val pages by produceState<List<Bitmap>>(emptyList(), bytes) {
        value = kotlinx.coroutines.withContext(Dispatchers.Default) {
            val f = File(ctx.cacheDir, "soal.pdf").apply { writeBytes(bytes) }
            val r = PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY))
            val l = (0 until r.pageCount).map { i ->
                val p = r.openPage(i); val w = 1200; val h = w * p.height / p.width
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(AColor.WHITE) }
                p.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); p.close(); b
            }
            r.close(); l
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    val sw = LocalConfiguration.current.screenWidthDp
    Box(modifier.background(Color(0xFFEDEDED))) {
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    if (ev.changes.size > 1) { scale = (scale * ev.calculateZoom()).coerceIn(0.6f, 4f); ev.changes.forEach { it.consume() } }
                } while (ev.changes.any { it.pressed })
            }
        }) {
            LazyColumn(Modifier.width((sw * scale).dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(pages) { _, b -> Image(b.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallFab("+") { scale = (scale + 0.25f).coerceAtMost(4f) }
            SmallFab("−") { scale = (scale - 0.25f).coerceAtLeast(0.6f) }
        }
    }
}

@Composable
fun SmallFab(t: String, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(Orange).clickable { onClick() }, Alignment.Center) {
        Text(t, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }

@Composable
fun ExamScreen(e: Exam, nama: String, kelas: String, onDone: (String) -> Unit) {
    val n = e.kunci.length
    val ans = remember { mutableStateListOf<Char>().apply { repeat(n) { add(' ') } } }
    var cur by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(e.durasi * 60) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (left > 0) { delay(1000); left-- }; onDone(ans.joinToString("")) }
    BackHandler {}
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(Orange).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.mapel, color = Color.White, fontWeight = FontWeight.Bold)
                Text(nama, color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
            Text("%02d:%02d".format(left / 60, left % 60), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        PdfView(e.pdf, Modifier.weight(1f).fillMaxWidth())
        LazyRow(Modifier.padding(vertical = 6.dp), contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(ans) { i, a ->
                val bg = if (a != ' ') Orange else Color.White
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                    .border(if (i == cur) 3.dp else 1.dp, DeepOrange, RoundedCornerShape(12.dp)).clickable { cur = i }, Alignment.Center) {
                    Text("${i + 1}", color = if (a != ' ') Color.White else Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("Soal ${cur + 1} dari $n", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in "ABCD") {
                val sel = ans[cur] == c
                Button({ ans[cur] = c }, Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (sel) Orange else Soft, contentColor = if (sel) Color.White else DeepOrange)) {
                    Text("$c", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigBtn("‹ Sebelum", Modifier.weight(1f), true) { if (cur > 0) cur-- }
            BigBtn("Sesudah ›", Modifier.weight(1f), true) { if (cur < n - 1) cur++ }
            BigBtn("Selesai", Modifier.weight(1f)) { confirm = true }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = {}, title = { Text("Kumpulkan Jawaban?", fontWeight = FontWeight.Bold) },
        text = { Text("Apakah anda yakin mengumpulkan jawaban?\nBelum dijawab: ${ans.count { it == ' ' }} soal") },
        confirmButton = { TextButton({ onDone(ans.joinToString("")) }) { Text("Ya, Kumpulkan", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ confirm = false }) { Text("Periksa Kembali") } })
}

@Composable
fun Hasil(h: Hasil, onHome: () -> Unit) {
    BackHandler { onHome() }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text("Ujian Selesai", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("${h.nama} • ${h.kelas}")
        Spacer(Modifier.height(20.dp))
        Box(Modifier.size(200.dp).clip(RoundedCornerShape(100.dp)).background(Orange), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SKOR", color = Color.White); Text("${h.skor}", color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Jawaban benar : ${h.benar}", fontWeight = FontWeight.SemiBold)
        Text("Jawaban salah : ${h.salah}", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        BigBtn("Kembali ke Beranda", onClick = onHome)
    }
}

@Composable
fun Riwayat(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val list = remember { loadHasil(ctx) }
    Page("Riwayat Ujian", onBack) {
        if (list.isEmpty()) Text("Belum ada riwayat ujian.")
        list.forEach {
            Card(colors = CardDefaults.cardColors(containerColor = Soft), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.padding(16.dp).fillMaxWidth()) {
                    Text(it.mapel, fontWeight = FontWeight.Bold); Text("${it.nama} • ${it.kelas}")
                    Text("Skor ${it.skor}  |  Benar ${it.benar}  |  Salah ${it.salah}", color = DeepOrange, fontWeight = FontWeight.SemiBold)
                    Text(it.waktu, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun Pin(onBack: () -> Unit, onOk: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    Page("Menu Guru", onBack) {
        Text("Masukkan PIN Guru")
        OutlinedTextField(pin, { if (it.length <= 6) pin = it }, Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        BigBtn("Masuk") { if (pin == "123456") onOk() else Toast.makeText(ctx, "PIN salah", Toast.LENGTH_SHORT).show() }
    }
}

@Composable
fun Guru(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var pdf by remember { mutableStateOf<ByteArray?>(null) }
    var pdfName by remember { mutableStateOf("Belum ada file") }
    var mapel by remember { mutableStateOf("") }; var kelas by remember { mutableStateOf("") }
    var durasi by remember { mutableStateOf("60") }; var token by remember { mutableStateOf("") }
    var kunci by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<File?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) { pdf = ctx.contentResolver.openInputStream(u)?.readBytes(); pdfName = u.lastPathSegment ?: "soal.pdf" }
    }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()
    @Composable fun Step(no: Int, t: String, c: @Composable ColumnScope.() -> Unit) = Card(colors = CardDefaults.cardColors(containerColor = Soft), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("$no. $t", fontWeight = FontWeight.Bold, color = DeepOrange); c() }
    }
    Page("Buat Soal", onBack) {
        Step(1, "Unggah PDF") { Text(pdfName); BigBtn("Pilih File PDF") { pick.launch(arrayOf("application/pdf")) } }
        Step(2, "Input Kunci Jawaban") {
            OutlinedTextField(kunci, { kunci = it.uppercase().filter { c -> c in "ABCD" } }, label = { Text("Contoh: ABCDABCD…") }, modifier = Modifier.fillMaxWidth())
            Text("Jumlah soal: ${kunci.length}")
        }
        Step(3, "Buat File JSON") {
            OutlinedTextField(mapel, { mapel = it }, label = { Text("Mata Pelajaran") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(kelas, { kelas = it }, label = { Text("Kelas") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(durasi, { durasi = it.filter(Char::isDigit) }, label = { Text("Durasi (menit)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(token, { token = it }, label = { Text("Token Ujian") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            BigBtn("Buat File JSON") {
                val p = pdf
                if (p == null || kunci.isEmpty() || mapel.isBlank() || token.isBlank() || durasi.isBlank()) toast("Lengkapi semua data (PDF, kunci, mapel, durasi, token)")
                else {
                    val o = JSONObject().put("mapel", mapel).put("kelas", kelas).put("durasi", durasi.toInt())
                        .put("token", token).put("kunci", kunci).put("pdf", Base64.encodeToString(p, Base64.NO_WRAP))
                    val f = File(ctx.cacheDir, "ujian").apply { mkdirs() }.let { File(it, "ujian_${mapel.replace(" ", "_")}_${kelas.replace(" ", "_")}.json") }
                    f.writeText(o.toString()); file = f; toast("File dibuat: ${f.name}")
                }
            }
        }
        Step(4, "Kirim File JSON") {
            Text(file?.name ?: "Belum ada file dibuat")
            BigBtn("Kirim File") {
                val f = file
                if (f == null) toast("Buat file JSON dulu") else {
                    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fp", f)
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Kirim ujian"))
                }
            }
        }
    }
}
