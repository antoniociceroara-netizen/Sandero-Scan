package br.com.antonio.sanderoatuadores;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Arrays;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Release do GitHub: versão pela tag e APK direto dos assets. */
public final class UpdateManifest {
    public final String versionName;
    public final String apkUrl;
    public final String assetName;
    public final String notes;

    private UpdateManifest(String versionName, String apkUrl,
                           String assetName, String notes) {
        this.versionName = versionName;
        this.apkUrl = apkUrl;
        this.assetName = assetName;
        this.notes = notes;
    }

    public static String requireHttps(String raw) throws IOException {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IOException("URL de atualização vazia.");
        }
        URL url;
        try { url = new URL(raw.trim()); }
        catch (MalformedURLException e) {
            throw new IOException("URL de atualização inválida.");
        }
        if (!"https".equalsIgnoreCase(url.getProtocol())
                || url.getHost() == null || url.getHost().isEmpty()
                || url.getUserInfo() != null) {
            throw new IOException("A fonte de atualização precisa ser HTTPS.");
        }
        return url.toString();
    }

    /** tag_name v3.1.7 -> 3.1.7; escolhe o asset .apk da release. */
    public static UpdateManifest parseGithubRelease(String json)
            throws IOException {
        Map<String, Object> map = MiniJson.asMap(MiniJson.parse(json));
        if (map == null) throw new IOException("Release do GitHub inválida.");
        String tag = MiniJson.asString(map.get("tag_name")).trim();
        String version = tag.startsWith("v") || tag.startsWith("V")
                ? tag.substring(1) : tag;
        if (!version.matches("[0-9]+(\\.[0-9]+)*")) {
            throw new IOException("Tag da release sem versão válida.");
        }
        String notes = MiniJson.asString(map.get("body")).trim();
        if (notes.length() > 500) notes = notes.substring(0, 500);
        String fallbackUrl = null, fallbackName = null;
        for (Object item : MiniJson.asList(map.get("assets"))) {
            Map<String, Object> asset = MiniJson.asMap(item);
            if (asset == null) continue;
            String name = MiniJson.asString(asset.get("name")).trim();
            if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) continue;
            String url = MiniJson.asString(
                    asset.get("browser_download_url")).trim();
            if (url.isEmpty()) continue;
            url = requireHttps(url);
            if (name.equals("sandero-scan-" + version + ".apk")
                    || name.equals("app-release.apk")) {
                return new UpdateManifest(version, url, name, notes);
            }
            if (fallbackUrl == null) { fallbackUrl = url; fallbackName = name; }
        }
        if (fallbackUrl != null) {
            return new UpdateManifest(version, fallbackUrl, fallbackName, notes);
        }
        throw new IOException("Release sem APK para baixar.");
    }


    private static final String REPO =
            "https://github.com/antoniociceroara-netizen/Sandero-Scan";

    /** Manifest direto pela tag: APK no padrao sandero-scan-<versao>.apk. */
    public static UpdateManifest fromTag(String tag) throws IOException {
        String version = tag == null ? "" : tag.trim();
        if (version.startsWith("v") || version.startsWith("V")) {
            version = version.substring(1);
        }
        if (!version.matches("[0-9]+(\\.[0-9]+)*")) {
            throw new IOException("Tag da release sem versão válida.");
        }
        String name = "sandero-scan-" + version + ".apk";
        return new UpdateManifest(version,
                REPO + "/releases/download/v" + version + "/" + name,
                name, "");
    }

    /**
     * Fallback sem API: feed releases.atom. A API sem login tem limite
     * baixo por IP e responde HTTP 403; o feed nao usa esse limite.
     * A primeira entrada e a release mais recente.
     */
    public static UpdateManifest parseReleasesAtom(String xml)
            throws IOException {
        if (xml == null) throw new IOException("Feed de releases vazio.");
        Matcher m = Pattern.compile(
                "/releases/tag/(v[0-9]+(?:\\.[0-9]+)*)")
                .matcher(xml);
        if (!m.find()) {
            throw new IOException("Feed de releases sem tag válida.");
        }
        return fromTag(m.group(1));
    }

    /** Fallback pelo redirect de releases/latest para releases/tag/vX. */
    public static UpdateManifest parseLatestRedirect(String finalUrl)
            throws IOException {
        if (finalUrl == null) {
            throw new IOException("Redirect de release vazio.");
        }
        Matcher m = Pattern.compile(
                "/releases/tag/(v[0-9]+(?:\\.[0-9]+)*)")
                .matcher(finalUrl);
        if (!m.find()) {
            throw new IOException("Redirect sem tag de release válida.");
        }
        return fromTag(m.group(1));
    }

    /** Compara certificados por conteúdo, não por referência dos arrays. */
    public static boolean sameSignatures(byte[][] a, byte[][] b) {
        return a != null && b != null && a.length > 0
                && Arrays.deepEquals(a, b);
    }

    public boolean isNewerThan(String currentVersionName) {
        return compareVersions(versionName, currentVersionName) > 0;
    }

    public static int compareVersions(String a, String b) {
        String[] pa = a.replaceFirst("^[vV]", "").split("\\.");
        String[] pb = b.replaceFirst("^[vV]", "").split("\\.");
        int n = Math.max(pa.length, pb.length);
        for (int i = 0; i < n; i++) {
            int va = i < pa.length ? parsePart(pa[i]) : 0;
            int vb = i < pb.length ? parsePart(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parsePart(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9].*$", "")); }
        catch (Exception e) { return 0; }
    }
}
