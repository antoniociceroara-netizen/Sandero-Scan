package br.com.antonio.sanderoatuadores;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Atualização igual ao exemplo: API releases/latest do repositório,
 * versão pela tag, APK direto dos assets. Confere pacote, versão e
 * assinatura antes de entregar ao instalador do Android.
 */
public final class AppUpdater {
    // Mesmo mecanismo do exemplo animesfire, no repo do próprio app.
    public static final String GITHUB_API_LATEST =
            "https://api.github.com/repos/antoniociceroara-netizen/Sandero-Scan/releases/latest";
    public static final String GITHUB_RELEASES_ATOM =
            "https://github.com/antoniociceroara-netizen/Sandero-Scan/releases.atom";
    public static final String GITHUB_RELEASES_LATEST =
            "https://github.com/antoniociceroara-netizen/Sandero-Scan/releases/latest";
    private static final String PREFS = "updates";
    private static final String KEY_LAST_CHECK = "last_check_ms";
    private static final long AUTO_INTERVAL_MS = 5L * 60 * 1000;
    private static final long MAX_APK_BYTES = 64L * 1024 * 1024;

    private final Context context;

    public AppUpdater(Context context) {
        this.context = context.getApplicationContext();
    }

    private SharedPreferences prefs() {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public int currentVersionCode() {
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28
                    ? (int) info.getLongVersionCode() : info.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    public String currentVersionName() {
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "0" : info.versionName;
        } catch (PackageManager.NameNotFoundException e) { return "0"; }
    }

    /** Verdadeiro se já passou o intervalo da verificação automática. */
    public boolean autoCheckDue() {
        long last = prefs().getLong(KEY_LAST_CHECK, 0);
        return System.currentTimeMillis() - last >= AUTO_INTERVAL_MS;
    }

    /**
     * Busca a última release. Chamar fora da thread principal.
     * API primeiro; se ela responder 403 (limite sem login por IP) ou
     * falhar, cai para o feed releases.atom e, por ultimo, para o
     * redirect releases/latest, com download direto do APK.
     */
    public UpdateManifest fetchManifest() throws IOException {
        IOException failure;
        try {
            UpdateManifest manifest = fetchFromApi();
            markChecked();
            return manifest;
        } catch (IOException e) { failure = e; }
        try {
            UpdateManifest manifest = fetchFromAtom();
            markChecked();
            return manifest;
        } catch (IOException e) { failure = e; }
        try {
            UpdateManifest manifest = fetchFromLatestRedirect();
            markChecked();
            return manifest;
        } catch (IOException e) { failure = e; }
        throw failure;
    }

    private void markChecked() {
        prefs().edit().putLong(KEY_LAST_CHECK,
                System.currentTimeMillis()).apply();
    }

    private UpdateManifest fetchFromApi() throws IOException {
        HttpURLConnection conn = open(GITHUB_API_LATEST,
                "application/vnd.github+json");
        try (InputStream in = conn.getInputStream()) {
            String json = new String(readLimited(in, 512 * 1024),
                    StandardCharsets.UTF_8);
            return UpdateManifest.parseGithubRelease(json);
        } finally { conn.disconnect(); }
    }

    private UpdateManifest fetchFromAtom() throws IOException {
        HttpURLConnection conn = open(GITHUB_RELEASES_ATOM,
                "application/atom+xml, application/xml, text/xml");
        try (InputStream in = conn.getInputStream()) {
            String xml = new String(readLimited(in, 512 * 1024),
                    StandardCharsets.UTF_8);
            return UpdateManifest.parseReleasesAtom(xml);
        } finally { conn.disconnect(); }
    }

    private UpdateManifest fetchFromLatestRedirect() throws IOException {
        HttpURLConnection conn = open(GITHUB_RELEASES_LATEST,
                "text/html");
        try {
            return UpdateManifest.parseLatestRedirect(
                    conn.getURL().toString());
        } finally { conn.disconnect(); }
    }

    /**
     * Baixa e valida o APK. Retorna o arquivo pronto para instalar.
     * Chamar fora da thread principal.
     */
    public File downloadApk(UpdateManifest manifest) throws IOException {
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Sem espaço para baixar a atualização.");
        }
        File apk = new File(dir,
                "sandero-scan-" + manifest.versionName + ".apk");
        HttpURLConnection conn = open(manifest.apkUrl,
                "application/octet-stream, */*");
        try (InputStream in = conn.getInputStream();
             OutputStream out = new FileOutputStream(apk)) {
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_APK_BYTES) {
                    throw new IOException("APK de atualização grande demais.");
                }
                out.write(buf, 0, n);
            }
            out.flush();
        } finally {
            conn.disconnect();
        }
        validatePackage(apk, manifest);
        return apk;
    }

    /** Mesmo pacote, versão maior e mesma assinatura do instalado. */
    private void validatePackage(File apk, UpdateManifest manifest)
            throws IOException {
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        PackageInfo archive = pm.getPackageArchiveInfo(
                apk.getAbsolutePath(), flags);
        if (archive == null
                || !context.getPackageName().equals(archive.packageName)) {
            apk.delete();
            throw new IOException("APK baixado não é o Sandero Scan.");
        }
        int code = Build.VERSION.SDK_INT >= 28
                ? (int) archive.getLongVersionCode()
                : archive.versionCode;
        if (code <= currentVersionCode()
                || archive.versionName == null
                || UpdateManifest.compareVersions(
                        archive.versionName, manifest.versionName) != 0) {
            apk.delete();
            throw new IOException("Versão do APK não confere com a tag.");
        }
        try {
            PackageInfo installed = pm.getPackageInfo(
                    context.getPackageName(), flags);
            if (!UpdateManifest.sameSignatures(signatures(installed),
                    signatures(archive))) {
                apk.delete();
                throw new IOException(
                        "Assinatura do APK diferente da instalada.");
            }
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("Não foi possível conferir a assinatura.");
        }
    }

    private static byte[][] signatures(PackageInfo info) {
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            sigs = info.signingInfo.getApkContentsSigners();
        } else {
            sigs = info.signatures;
        }
        if (sigs == null) return new byte[0][];
        byte[][] out = new byte[sigs.length][];
        for (int i = 0; i < sigs.length; i++) out[i] = sigs[i].toByteArray();
        Arrays.sort(out, (a, b) -> Arrays.compare(a, b));
        return out;
    }

    public boolean canInstall() {
        return Build.VERSION.SDK_INT < 26
                || context.getPackageManager().canRequestPackageInstalls();
    }

    /** Entrega ao instalador; o Android pede a confirmação na tela. */
    public void install(File apk) throws IOException {
        PackageInstaller installer =
                context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        int sessionId = installer.createSession(params);
        PackageInstaller.Session session = null;
        try {
            session = installer.openSession(sessionId);
            // Fecha entrada e saída antes do commit. Confirmar a sessão
            // com o arquivo ainda aberto faz o Android recusar com
            // IOException: Files still open.
            writeApkToSession(session, apk);
            Intent intent = new Intent(context,
                    UpdateInstallReceiver.class);
            intent.setAction("br.com.antonio.sanderoatuadores.INSTALL");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) {
                flags |= PendingIntent.FLAG_MUTABLE;
            }
            PendingIntent pending = PendingIntent.getBroadcast(
                    context, sessionId, intent, flags);
            session.commit(pending.getIntentSender());
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(sessionId);
            throw e;
        } finally {
            if (session != null) session.close();
        }
    }

    private static void writeApkToSession(
            PackageInstaller.Session session, File apk)
            throws IOException {
        try (InputStream in = new FileInputStream(apk);
             OutputStream out = session.openWrite(
                     "sandero-scan.apk", 0, apk.length())) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            session.fsync(out);
        }
    }

    private HttpURLConnection open(String url, String accept)
            throws IOException {
        HttpURLConnection conn = (HttpURLConnection)
                new URL(UpdateManifest.requireHttps(url)).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent",
                "SanderoScan/" + currentVersionName()
                        + " (Android; updater)");
        conn.setRequestProperty("Accept", accept);
        if (url.startsWith("https://api.github.com/")) {
            conn.setRequestProperty("X-GitHub-Api-Version",
                    "2022-11-28");
        }
        conn.setUseCaches(false);
        conn.setRequestProperty("Cache-Control", "no-cache");
        conn.setRequestProperty("Pragma", "no-cache");
        int status = conn.getResponseCode();
        if (status < 200 || status >= 300) {
            conn.disconnect();
            throw new IOException("Fonte de atualização respondeu HTTP "
                    + status + ".");
        }
        // Redirect não pode cair para HTTP.
        UpdateManifest.requireHttps(conn.getURL().toString());
        return conn;
    }

    private static byte[] readLimited(InputStream in, int max)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (out.size() + n > max) {
                throw new IOException("Resposta de atualização grande demais.");
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

}
