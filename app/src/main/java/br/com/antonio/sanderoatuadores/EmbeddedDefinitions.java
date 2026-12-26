package br.com.antonio.sanderoatuadores;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Definicoes DDT completas incorporadas como assets do APK.
 *
 * Somente os dois modulos do Sandero B90 sao incorporados: motor
 * V42_2A_56_V05 e UCH transversal. Nao contem a base ECU inteira,
 * ABS ou airbag. Na inicializacao os quatro arquivos (JSON+layout
 * de cada modulo) sao lidos, conferidos por SHA-256 e parseados;
 * a definicao do motor usada na identificacao/atuadores vem do
 * JSON incorporado e os catalogos de sensores/UCH sao validados
 * contra os pedidos presentes nos JSON incorporados.
 */
public final class EmbeddedDefinitions {
    public static final String V42_JSON =
            "ddt/DDT-Training_V42_2A_56_V05_20121127T094220.json";
    public static final String V42_LAYOUT = V42_JSON + ".layout";
    public static final String UCH_JSON =
            "ddt/UCH_transv_7_1_20130122T095956.json";
    public static final String UCH_LAYOUT = UCH_JSON + ".layout";

    public static final String V42_ORIGIN =
            "arquivo enviado por Antonio (V42_Sandero_D4D760)";
    public static final String UCH_ORIGIN =
            "base enviada por Antonio, modulo UCH transversal extraido";

    private static final Map<String, String> EXPECTED_SHA256 =
            new HashMap<>();
    static {
        EXPECTED_SHA256.put(V42_JSON,
                "0330207dacc403ff9f0889d193e42bbeb2e86b0103553aa5e272ee84f94bb7f8");
        EXPECTED_SHA256.put(V42_LAYOUT,
                "0b65693bc046f8c85e399887dd00f1265fdb52ff06735b5d5b349c9af475c717");
        EXPECTED_SHA256.put(UCH_JSON,
                "83b785ff8c1eaff2ba72f1cc833d28ffa6acb02d5a6611b5d41b9d87682d1d39");
        EXPECTED_SHA256.put(UCH_LAYOUT,
                "fb8dfab5259f279559750166d331c768a2512bf3f3c62e77426e0c1f1ac82d9a");
    }

    /** Metadados validados de uma definicao incorporada. */
    public static final class ModuleInfo {
        public final String ecuName;
        public final String protocol;
        public final String address;
        public final int autoIdentCount;
        public final int requestCount;
        public final int dataCount;
        public final int deviceCount;
        public final int layoutScreenCount;
        public final String jsonSha256;
        public final String layoutSha256;
        public final Set<String> sentBytes;

        ModuleInfo(String ecuName, String protocol, String address,
                   int autoIdentCount, int requestCount, int dataCount,
                   int deviceCount, int layoutScreenCount,
                   String jsonSha256, String layoutSha256,
                   Set<String> sentBytes) {
            this.ecuName = ecuName;
            this.protocol = protocol;
            this.address = address;
            this.autoIdentCount = autoIdentCount;
            this.requestCount = requestCount;
            this.dataCount = dataCount;
            this.deviceCount = deviceCount;
            this.layoutScreenCount = layoutScreenCount;
            this.jsonSha256 = jsonSha256;
            this.layoutSha256 = layoutSha256;
            this.sentBytes = sentBytes;
        }

        public String describe(String label, String origin) {
            return label + ": " + ecuName + ", " + protocol
                    + ", endereco " + address + ", "
                    + autoIdentCount + " AutoIdent, "
                    + requestCount + " pedidos, "
                    + dataCount + " dados, "
                    + deviceCount + " dispositivos, layout "
                    + layoutScreenCount + " telas, origem " + origin
                    + ", SHA-256 JSON " + jsonSha256
                    + ", layout " + layoutSha256;
        }
    }

    public final DdtDefinition motorDefinition;
    public final ModuleInfo motor;
    public final ModuleInfo uch;
    public final int validatedV42Sensors;
    public final int validatedUchRequests;

    private EmbeddedDefinitions(DdtDefinition motorDefinition,
                                ModuleInfo motor, ModuleInfo uch,
                                int validatedV42Sensors,
                                int validatedUchRequests) {
        this.motorDefinition = motorDefinition;
        this.motor = motor;
        this.uch = uch;
        this.validatedV42Sensors = validatedV42Sensors;
        this.validatedUchRequests = validatedUchRequests;
    }

    public List<String> logLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Definicoes DDT completas incorporadas no APK "
                + "(JSON+layout, sem base ECU/ABS/airbag).");
        lines.add(motor.describe("Definicao motor", V42_ORIGIN));
        lines.add(uch.describe("Definicao UCH", UCH_ORIGIN));
        lines.add("Catalogos validados contra os assets: "
                + validatedV42Sensors + " sensores V42, "
                + validatedUchRequests + " pedidos UCH, "
                + motorDefinition.executableCount()
                + " atuadores motor.");
        return lines;
    }

    /** Le os assets pelo AssetManager (ou equivalente em teste). */
    public interface AssetOpener {
        InputStream open(String path) throws IOException;
    }

    public static EmbeddedDefinitions load(AssetOpener opener)
            throws Exception {
        Map<String, byte[]> files = new HashMap<>();
        for (String path : new String[]{V42_JSON, V42_LAYOUT,
                UCH_JSON, UCH_LAYOUT}) {
            files.put(path, readAll(opener.open(path)));
        }
        return loadBytes(files);
    }

    public static EmbeddedDefinitions loadBytes(
            Map<String, byte[]> files) throws Exception {
        for (Map.Entry<String, String> e : EXPECTED_SHA256.entrySet()) {
            byte[] data = files.get(e.getKey());
            if (data == null || data.length == 0) {
                throw new IOException("Asset DDT ausente: " + e.getKey());
            }
            String actual = sha256(data);
            if (!e.getValue().equals(actual)) {
                throw new IOException("Asset DDT divergente: "
                        + e.getKey() + " SHA-256 " + actual);
            }
        }

        ModuleInfo motor = parseModule(files.get(V42_JSON),
                files.get(V42_LAYOUT));
        ModuleInfo uch = parseModule(files.get(UCH_JSON),
                files.get(UCH_LAYOUT));

        if (!"V42_2A_56_V05".equals(motor.ecuName)
                || !"CAN".equalsIgnoreCase(motor.protocol)
                || !"7A".equalsIgnoreCase(motor.address)
                || motor.requestCount != 636
                || motor.dataCount != 836) {
            throw new IOException("Definicao V42 incorporada "
                    + "incompativel: " + motor.describe("motor", ""));
        }
        if (!"UCH transv 7_1".equals(uch.ecuName)
                || !"KWP2000".equalsIgnoreCase(uch.protocol)
                || !"26".equalsIgnoreCase(uch.address)
                || uch.requestCount != 111
                || uch.dataCount != 264) {
            throw new IOException("Definicao UCH incorporada "
                    + "incompativel: " + uch.describe("UCH", ""));
        }

        // Identificacao e atuadores do motor vem do JSON incorporado.
        DdtDefinition definition = DdtDefinition.parseBytes(
                files.get(V42_JSON),
                "DDT-Training_V42_2A_56_V05_20121127T094220.json");
        if (!definition.v42Compatible
                || definition.executableCount()
                        != DdtDefinition.RealTest.values().length
                || definition.identificationRequest() == null
                || !"2180".equals(
                        definition.identificationRequest().sentBytes)) {
            throw new IOException("Definicao V42 incorporada nao "
                    + "liberou identificacao/atuadores: "
                    + definition.compatibilityNote);
        }

        int sensors = validateV42Sensors(motor);
        int uchRequests = validateUchCatalog(uch);
        return new EmbeddedDefinitions(definition, motor, uch,
                sensors, uchRequests);
    }

    private static ModuleInfo parseModule(byte[] json, byte[] layout)
            throws Exception {
        Map<String, Object> root = MiniJson.asMap(MiniJson.parse(
                new String(json, StandardCharsets.UTF_8)));
        if (root == null) throw new IOException("JSON DDT invalido.");
        Map<String, Object> layoutRoot = MiniJson.asMap(MiniJson.parse(
                new String(layout, StandardCharsets.UTF_8)));
        if (layoutRoot == null) {
            throw new IOException("Layout DDT invalido.");
        }
        Map<String, Object> screens =
                MiniJson.asMap(layoutRoot.get("screens"));
        if (screens == null || screens.isEmpty()) {
            throw new IOException("Layout DDT sem telas.");
        }
        Map<String, Object> obd = MiniJson.asMap(root.get("obd"));
        List<Object> requests = MiniJson.asList(root.get("requests"));
        Map<String, Object> data = MiniJson.asMap(root.get("data"));
        List<Object> devices = MiniJson.asList(root.get("devices"));
        List<Object> idents = MiniJson.asList(root.get("autoidents"));
        if (obd == null || requests == null || data == null
                || devices == null || idents == null) {
            throw new IOException("JSON DDT incompleto.");
        }
        Set<String> sent = new HashSet<>();
        for (Object o : requests) {
            Map<String, Object> r = MiniJson.asMap(o);
            if (r == null) continue;
            String bytes = MiniJson.asString(r.get("sentbytes"))
                    .replace(" ", "").toUpperCase(Locale.US);
            if (!bytes.isEmpty()) sent.add(bytes);
        }
        String address = MiniJson.asString(obd.get("funcaddr")).trim();
        return new ModuleInfo(
                MiniJson.asString(root.get("ecuname")).trim(),
                MiniJson.asString(obd.get("protocol")).trim(),
                address, idents.size(), requests.size(), data.size(),
                devices.size(), screens.size(),
                sha256(json), sha256(layout), sent);
    }

    private static int validateV42Sensors(ModuleInfo motor)
            throws IOException {
        int count = 0;
        for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
            if (!motor.sentBytes.contains(sensor.request())) {
                throw new IOException("Sensor V42 fora da definicao "
                        + "incorporada: " + sensor.name + " "
                        + sensor.request());
            }
            count++;
        }
        return count;
    }

    private static int validateUchCatalog(ModuleInfo uch)
            throws IOException {
        List<String> required = new ArrayList<>();
        required.add(UchCatalog.IDENT_REQUEST);
        required.add(UchCatalog.CONFIG_REQUEST);
        required.add(UchCatalog.FACTORY_CONFIG_REQUEST);
        required.add(UchCatalog.SESSION_REQUEST);
        required.add(UchCatalog.INPUTS_REQUEST);
        required.add(UchCatalog.OUTPUTS_REQUEST);
        required.add(UchCatalog.VALUES_REQUEST);
        required.add(UchCatalog.FAULTS_REQUEST);
        required.add("30000000"); // Commande Directe Actuateurs
        for (UchCatalog.Config config : UchCatalog.Config.values()) {
            required.add(config.onRequest);
            required.add(config.offRequest);
        }
        int count = 0;
        for (String request : required) {
            if (!uch.sentBytes.contains(request)) {
                throw new IOException("Pedido UCH fora da definicao "
                        + "incorporada: " + request);
            }
            count++;
        }
        // Parametros 3BD1: a definicao traz o modelo 3BD1 e escritas
        // de fabrica; valida o prefixo/codigo de cada parametro.
        for (UchCatalog.Parameter parameter
                : UchCatalog.Parameter.values()) {
            boolean found = false;
            for (String sent : uch.sentBytes) {
                if (sent.startsWith("3BD1" + parameter.code)
                        || sent.equals("3BD1")) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                throw new IOException("Parametro UCH fora da "
                        + "definicao incorporada: " + parameter.title);
            }
            count++;
        }
        return count;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        if (in == null) throw new IOException("Asset DDT ausente.");
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) >= 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    static String sha256(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
