package br.com.antonio.sanderoatuadores;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Definicao completa incorporada para o Sandero 2009/10 D4D (V42_2A) e, como
 * opcao secundaria, definicao ECU DDT importada pelo usuario: XML
 * DDT2000, JSON DDT4All ou ZIP contendo um desses arquivos.
 *
 * O plano embutido contem somente os dados minimos de interface
 * necessarios aos testes Output Control e a trava de identificacao;
 * nao contem JSON/layout nem base proprietaria completa. A importacao
 * continua disponivel, mas nao e etapa de uso normal.
 */
public final class DdtDefinition {
    /** Origem do definicao completa incorporada (nao e a base completa). */
    public static final String DEFINITION_SOURCE =
            "V42_2A_56_V05 (JSON+layout completos incorporados no APK)";
    public static final String DEFINITION_VERSION =
            "V42_2A Vdiag 04/06, PIV, software 002A, versoes "
                    + "0042/0044/0050/0056, endereco 7A/CAN 7E0-7E8";
    private static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    private static final int MAX_XML_BYTES = 16 * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 4000;

    public enum RealTest {
        INJECTOR_1("Bico 1", "AC005"),
        INJECTOR_2("Bico 2", "AC006"),
        INJECTOR_3("Bico 3", "AC007"),
        INJECTOR_4("Bico 4", "AC008"),
        FUEL_PUMP("Bomba", "AC015"),
        CANISTER("Cânister", "AC017"),
        THROTTLE("Borboleta", "AC027"),
        FAN_LOW("Ventoinha baixa", "AC038"),
        FAN_HIGH("Ventoinha alta", "AC039"),
        AC_RELAY("Relé do ar-condicionado", "Opcional", true),
        PTC_1("Aquecedor PTC 1", "Opcional", true),
        PTC_2("Aquecedor PTC 2", "Opcional", true),
        PTC_3("Aquecedor PTC 3", "Opcional", true);

        public final String title;
        public final String workshopCode;
        public final boolean optionalEquipment;
        RealTest(String title, String workshopCode) {
            this(title, workshopCode, false);
        }
        RealTest(String title, String workshopCode, boolean optional) {
            this.title = title;
            this.workshopCode = workshopCode;
            this.optionalEquipment = optional;
        }
    }

    public static final class RequestDef {
        public final String name;
        public final String sentBytes;
        public final String replyBytes;
        public final int minBytes;
        public final boolean manualSend;
        public final boolean hasSendDataItems;

        RequestDef(String name, String sentBytes, String replyBytes,
                   int minBytes, boolean manualSend, boolean hasSendDataItems) {
            this.name = name;
            this.sentBytes = sentBytes;
            this.replyBytes = replyBytes;
            this.minBytes = minBytes;
            this.manualSend = manualSend;
            this.hasSendDataItems = hasSendDataItems;
        }
    }

    /** Entrada AutoIdent da definicao (identidade esperada da ECU). */
    public static final class AutoIdent {
        public final String diagVersion;
        public final String supplier;
        public final String software;
        public final String version;
        AutoIdent(String d, String sup, String soft, String v) {
            diagVersion = d; supplier = sup; software = soft; version = v;
        }
        public String describe() {
            return "Vdiag " + diagVersion + ", fornecedor " + supplier
                    + ", software " + software + ", versao " + version;
        }
    }

    /** Identidade lida da ECU real (somente leitura, pedido 2180). */
    public static final class EcuIdentification {
        public final int diagVersion;
        public final String supplier;
        public final String software;
        public final String version;
        EcuIdentification(int d, String sup, String soft, String v) {
            diagVersion = d; supplier = sup; software = soft; version = v;
        }
        public String describe() {
            return "Vdiag " + diagVersion + ", fornecedor " + supplier
                    + ", software " + software + ", versao " + version;
        }
    }

    public static final class SequenceStep {
        public final RequestDef request;
        public final long delayMs;
        SequenceStep(RequestDef request, long delayMs) {
            this.request = request;
            this.delayMs = delayMs;
        }
    }

    /** Plano de teste real embutido ou derivado de arquivo importado. */
    /** Janela curta de observacao do app (a definicao nao traz duracao). */
    public static final long OUTPUT_CONTROL_OBSERVE_MS = 3000L;

    public static final class TestPlan {
        public final RealTest test;
        public final String sourceName;
        public final List<SequenceStep> steps;
        public final List<RequestDef> stopRequests;
        public final List<String> blockers;
        /** JSON DDT4All Output Control: id do atuador, ou -1 no XML. */
        public final int outputControlId;
        public final RequestDef identificationRequest;
        public final RequestDef sessionRequest;
        public final RequestDef testerPresentRequest;
        public final RequestDef defaultSessionRequest;

        TestPlan(RealTest test, String sourceName, List<SequenceStep> steps,
                 List<RequestDef> stopRequests, List<String> blockers) {
            this(test, sourceName, steps, stopRequests, blockers,
                    -1, null, null, null, null);
        }

        TestPlan(RealTest test, String sourceName, List<SequenceStep> steps,
                 List<RequestDef> stopRequests, List<String> blockers,
                 int outputControlId, RequestDef identificationRequest,
                 RequestDef sessionRequest,
                 RequestDef testerPresentRequest,
                 RequestDef defaultSessionRequest) {
            this.test = test;
            this.sourceName = sourceName;
            this.steps = Collections.unmodifiableList(steps);
            this.stopRequests = Collections.unmodifiableList(stopRequests);
            this.blockers = Collections.unmodifiableList(blockers);
            this.outputControlId = outputControlId;
            this.identificationRequest = identificationRequest;
            this.sessionRequest = sessionRequest;
            this.testerPresentRequest = testerPresentRequest;
            this.defaultSessionRequest = defaultSessionRequest;
        }

        public boolean isOutputControl() { return outputControlId >= 0; }

        public boolean executable() { return blockers.isEmpty() && !steps.isEmpty(); }

        public String describe() {
            StringBuilder sb = new StringBuilder();
            sb.append(test.title);
            if (executable()) {
                sb.append("\nDuração: ")
                        .append(OUTPUT_CONTROL_OBSERVE_MS / 1000).append(" s");
                sb.append("\nIdentificação da central: antes do teste");
                sb.append("\nParada: automática");
            } else {
                sb.append("\nTeste indisponível");
                for (String b : blockers) sb.append("\n• ").append(b);
            }
            return sb.toString();
        }
    }

    public final String fileName;
    public final String innerFileName;
    public final String sha256;
    public final String targetName;
    public final String protocol;
    public final String baudrate;
    public final String canSendId;
    public final String canReceiveId;
    public final String functionalAddress;
    public final List<String> elmInitCommands;
    public final List<String> autoIdent;
    public final List<AutoIdent> autoIdents;
    public final Map<String, RequestDef> requests;
    public final String format;
    public final String transportNote;
    public final boolean exampleOnly;
    public final boolean v42Compatible;
    public final boolean builtIn;
    public final String compatibilityNote;
    public final Map<RealTest, TestPlan> plans;

    private DdtDefinition(Builder b) {
        fileName = b.fileName;
        innerFileName = b.innerFileName;
        sha256 = b.sha256;
        targetName = b.targetName;
        protocol = b.protocol;
        baudrate = b.baudrate;
        canSendId = b.canSendId;
        canReceiveId = b.canReceiveId;
        functionalAddress = b.functionalAddress;
        elmInitCommands = Collections.unmodifiableList(b.elmInitCommands);
        autoIdent = Collections.unmodifiableList(b.autoIdent);
        autoIdents = Collections.unmodifiableList(b.autoIdents);
        requests = Collections.unmodifiableMap(b.requests);
        format = b.format;
        transportNote = b.transportNote;
        exampleOnly = b.exampleOnly;
        v42Compatible = b.v42Compatible;
        builtIn = b.builtIn;
        compatibilityNote = b.compatibilityNote;
        plans = Collections.unmodifiableMap(buildPlans(b));
    }

    public RequestDef identificationRequest() {
        for (TestPlan plan : plans.values()) {
            if (plan.identificationRequest != null) {
                return plan.identificationRequest;
            }
        }
        return null;
    }

    public int executableCount() {
        int n = 0;
        for (TestPlan p : plans.values()) if (p.executable()) n++;
        return n;
    }

    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(builtIn ? "Definição: " + DEFINITION_SOURCE
                : "Arquivo: " + fileName);
        if (builtIn) sb.append("\nVersão: ").append(DEFINITION_VERSION);
        sb.append("\nCentral: ")
                .append(targetName.isEmpty() ? "não identificada" : targetName);
        sb.append("\nTestes disponíveis: ").append(executableCount())
                .append("/").append(plans.size());
        for (TestPlan p : plans.values()) {
            if (!p.executable()) {
                sb.append("\n• ").append(p.test.title).append(": ")
                        .append(join(p.blockers, "; "));
            }
        }
        if (!builtIn && !sha256.isEmpty()) {
            sb.append("\nSHA-256: ").append(sha256);
        }
        return sb.toString();
    }

    /**
     * Plano minimo pronto para o Sandero 2009/10 1.0 16V D4D .
     * Somente interface necessaria: identidade aceita, transporte,
     * sessoes, identificacao somente leitura e IDs Output Control.
     * Nao e a definicao/base completa e nao dispensa a conferencia da
     * identidade da ECU real antes de qualquer atuador.
     */
    public static DdtDefinition builtInSandero2009V42() {
        Builder b = new Builder();
        b.builtIn = true;
        b.fileName = "embutida";
        b.innerFileName = "";
        b.sha256 = "";
        b.format = "V42_2A";
        b.planSource = "embutida";
        b.targetName = "V42_2A";
        b.protocol = "CAN";
        b.canSendId = "7E0";
        b.canReceiveId = "7E8";
        b.functionalAddress = "7A";
        b.transportNote = "CAN 7E0/7E8";
        b.v42Compatible = true;
        b.compatibilityNote = "V42_2A";
        b.jsonOutputControl = true;

        String[] versions = {"0042", "0044", "0050", "0056"};
        for (String diag : new String[]{"4", "6"}) {
            for (String version : versions) {
                b.autoIdents.add(new AutoIdent(diag, "PIV", "002A", version));
                b.autoIdent.add("Vdiag " + diag + " PIV soft 002A versao "
                        + version);
            }
        }

        b.jsonIdentification = new RequestDef(
                "DataRead.Identification.RenaultR2", "2180", "6180",
                26, false, false);
        b.jsonSession = new RequestDef(
                "StartDiagnosticSession.ExtendedDiagnostic",
                "10C0", "50C0", 2, true, false);
        b.jsonDefaultSession = new RequestDef(
                "StartDiagnosticSession.Default", "1081", "5081",
                2, true, false);
        b.jsonTesterPresent = new RequestDef(
                "TesterPresent.WithResponse", "3E01", "7E",
                1, false, false);
        RequestDef[] minimalRequests = {
                b.jsonIdentification, b.jsonSession, b.jsonDefaultSession,
                b.jsonTesterPresent,
                new RequestDef("Output Control", "300000", "700000",
                        3, true, false)};
        for (RequestDef request : minimalRequests) {
            b.requests.put(request.name, request);
        }

        b.jsonActuatorIds.put(RealTest.THROTTLE, 1);
        b.jsonActuatorIds.put(RealTest.FUEL_PUMP, 2);
        b.jsonActuatorIds.put(RealTest.FAN_LOW, 3);
        b.jsonActuatorIds.put(RealTest.FAN_HIGH, 4);
        b.jsonActuatorIds.put(RealTest.CANISTER, 32);
        b.jsonActuatorIds.put(RealTest.INJECTOR_1, 53);
        b.jsonActuatorIds.put(RealTest.INJECTOR_2, 54);
        b.jsonActuatorIds.put(RealTest.INJECTOR_3, 55);
        b.jsonActuatorIds.put(RealTest.INJECTOR_4, 56);
        b.jsonActuatorIds.put(RealTest.AC_RELAY, 39);
        b.jsonActuatorIds.put(RealTest.PTC_1, 68);
        b.jsonActuatorIds.put(RealTest.PTC_2, 69);
        b.jsonActuatorIds.put(RealTest.PTC_3, 70);
        return new DdtDefinition(b);
    }

    // ===================== Importação (opcional) =====================

    public static DdtDefinition parse(InputStream in, String fileName)
            throws Exception {
        byte[] data = readAll(in, MAX_FILE_BYTES);
        return parseBytes(data, fileName == null ? "definicao.xml" : fileName);
    }

    public static DdtDefinition parseBytes(byte[] data, String fileName)
            throws Exception {
        if (data == null || data.length == 0) {
            throw new IOException("Arquivo vazio.");
        }
        String sha = sha256(data);
        if (isZip(data)) {
            List<Builder> candidates = new ArrayList<>();
            ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data));
            ZipEntry entry;
            int count = 0;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_ZIP_ENTRIES) {
                    throw new IOException("ZIP com arquivos demais.");
                }
                String name = entry.getName();
                String lowerName = name.toLowerCase(Locale.US);
                if (entry.isDirectory()
                        || !(lowerName.endsWith(".xml")
                                || lowerName.endsWith(".json"))) {
                    // .json.layout e afins nao sao definicao; ignora.
                    continue;
                }
                byte[] content = readAll(zip, MAX_XML_BYTES);
                try {
                    candidates.add(lowerName.endsWith(".json")
                            ? parseJson(content, fileName, name, sha)
                            : parseXml(content, fileName, name, sha));
                } catch (Exception ignored) {
                    // ZIP de base tem arquivos que nao sao de ECU; ignora.
                }
            }
            if (candidates.isEmpty()) {
                throw new IOException("Definição não encontrada no ZIP.");
            }
            Builder best = null;
            int bestScore = -1;
            for (Builder c : candidates) {
                int score = (c.v42Compatible ? 1000 : 0)
                        + c.mappedCount() * 10 + Math.min(c.requests.size(), 99);
                if (score > bestScore) { bestScore = score; best = c; }
            }
            return new DdtDefinition(best);
        }
        String head = new String(data, 0, Math.min(data.length, 512),
                StandardCharsets.UTF_8).trim();
        if (head.startsWith("{")
                || fileName.toLowerCase(Locale.US).endsWith(".json")) {
            return new DdtDefinition(parseJson(data, fileName, fileName, sha));
        }
        return new DdtDefinition(parseXml(data, fileName, fileName, sha));
    }

    private static Builder parseXml(byte[] xml, String fileName,
                                    String innerName, String sha)
            throws Exception {
        String head = new String(xml, 0, Math.min(xml.length, 4096),
                StandardCharsets.UTF_8).toUpperCase(Locale.US);
        if (head.contains("<!DOCTYPE") || head.contains("<!ENTITY")) {
            throw new IOException("XML recusado: DOCTYPE/ENTITY.");
        }
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.setExpandEntityReferences(false);
        setFeature(factory,
                "http://apache.org/xml/features/disallow-doctype-decl", true);
        setFeature(factory,
                "http://xml.org/sax/features/external-general-entities", false);
        setFeature(factory,
                "http://xml.org/sax/features/external-parameter-entities", false);
        setFeature(factory,
                "http://apache.org/xml/features/nonvalidating/load-external-dtd",
                false);
        try { factory.setXIncludeAware(false); } catch (Exception ignored) {}
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(new ByteArrayInputStream(xml));

        Builder b = new Builder();
        b.fileName = fileName;
        b.innerFileName = innerName;
        b.sha256 = sha;

        StringBuilder metadata = new StringBuilder();
        metadata.append(fileName).append(' ').append(innerName).append(' ');

        NodeList all = doc.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            String tag = e.getTagName();
            String lower = tag.toLowerCase(Locale.US);
            NamedNodeMap attrs = e.getAttributes();
            for (int a = 0; a < attrs.getLength(); a++) {
                Node attr = attrs.item(a);
                metadata.append(tag).append(' ').append(attr.getNodeName())
                        .append('=').append(attr.getNodeValue()).append(' ');
                captureTransport(b, lower, attr.getNodeName(),
                        attr.getNodeValue());
            }
            if ("target".equals(lower) && b.targetName.isEmpty()) {
                b.targetName = firstAttr(e, "Name", "name", "Label", "label");
            }
            if ("autoident".equals(lower) || "ident".equals(lower)) {
                StringBuilder id = new StringBuilder();
                for (int a = 0; a < attrs.getLength(); a++) {
                    Node attr = attrs.item(a);
                    if (id.length() > 0) id.append(' ');
                    id.append(attr.getNodeName()).append('=')
                            .append(attr.getNodeValue());
                }
                if (id.length() > 0) b.autoIdent.add(id.toString());
            }
            if (lower.contains("protocol") && b.protocol.isEmpty()) {
                String v = firstAttr(e, "Name", "name", "Value", "value");
                if (v.isEmpty()) v = text(e);
                if (!v.isEmpty()) b.protocol = v.trim();
            }
            String txt = text(e);
            if (!txt.isEmpty() && txt.length() <= 80) {
                captureTransport(b, lower, tag, txt);
                if (txt.toUpperCase(Locale.US).startsWith("AT")
                        && (lower.contains("init") || lower.contains("elm"))) {
                    for (String cmd : txt.split("[;\\r\\n]+")) {
                        String c = cmd.trim().toUpperCase(Locale.US);
                        if (c.matches("AT[A-Z0-9 ]{1,24}")) {
                            b.elmInitCommands.add(c.replace(" ", ""));
                        }
                    }
                }
            }
        }

        NodeList reqNodes = doc.getElementsByTagName("Request");
        for (int i = 0; i < reqNodes.getLength(); i++) {
            Element e = (Element) reqNodes.item(i);
            String name = firstAttr(e, "Name", "name");
            if (name.isEmpty()) continue;
            String sent = "";
            String reply = "";
            int minBytes = 0;
            boolean manual = false;
            boolean sendDataItems = false;
            NodeList children = e.getChildNodes();
            for (int c = 0; c < children.getLength(); c++) {
                if (children.item(c).getNodeType() != Node.ELEMENT_NODE) continue;
                Element child = (Element) children.item(c);
                String tag = child.getTagName();
                if ("ManuelSend".equals(tag) || "ManualSend".equals(tag)) {
                    manual = true;
                } else if ("Sent".equals(tag)) {
                    sent = childText(child, "SentBytes");
                    sendDataItems = child.getElementsByTagName("DataItem")
                            .getLength() > 0;
                } else if ("Received".equals(tag)) {
                    reply = childText(child, "ReplyBytes");
                    minBytes = parseInt(firstAttr(child, "MinBytes",
                            "minBytes"), 0);
                }
            }
            b.requests.put(name, new RequestDef(name, normalizeHex(sent),
                    normalizeHex(reply), minBytes, manual, sendDataItems));
        }

        NodeList buttons = doc.getElementsByTagName("Button");
        for (int i = 0; i < buttons.getLength(); i++) {
            Element e = (Element) buttons.item(i);
            String name = firstAttr(e, "Name", "name", "Label", "label");
            List<String[]> sends = new ArrayList<>();
            NodeList sendNodes = e.getElementsByTagName("Send");
            for (int s = 0; s < sendNodes.getLength(); s++) {
                Element send = (Element) sendNodes.item(s);
                String req = firstAttr(send, "RequestName", "requestName",
                        "Name", "name");
                String delay = firstAttr(send, "Delay", "delay");
                if (!req.isEmpty()) sends.add(new String[]{req, delay});
            }
            if (!name.isEmpty() && !sends.isEmpty()) {
                b.buttons.put(name, sends);
            }
        }

        String meta = normalize(metadata.toString());
        b.exampleOnly = meta.contains("exemplo ficticio")
                || meta.contains("example only")
                || meta.contains("ficticio")
                || normalize(innerName).contains("exemplo");
        boolean hasV42 = containsToken(meta, "v42");
        String vdiag = findVdiag(meta);
        boolean knownVdiag = vdiag.equals("04") || vdiag.equals("05")
                || vdiag.equals("06") || vdiag.equals("14")
                || vdiag.equals("16") || vdiag.equals("18");
        boolean vehicleHint = meta.contains("d4d") || meta.contains("sandero")
                || meta.contains("logan") || meta.contains("x90")
                || meta.contains("duster") || meta.contains("x79");
        b.v42Compatible = hasV42 && (knownVdiag || vehicleHint);
        if (b.exampleOnly) {
            b.compatibilityNote = "exemplo fictício";
        } else if (b.v42Compatible) {
            b.compatibilityNote = "V42 identificada"
                    + (vdiag.isEmpty() ? "" : ", Vdiag " + vdiag)
                    + (vehicleHint ? ", D4D" : "");
        } else if (hasV42) {
            b.compatibilityNote = "V42 não verificada";
        } else {
            b.compatibilityNote = "central não verificada";
        }
        if (b.protocol.isEmpty()) {
            if (meta.contains("kwp2000") || meta.contains("kwp")) {
                b.protocol = "KWP2000";
            } else if (meta.contains("iso8")) {
                b.protocol = "ISO8";
            } else if (!b.canSendId.isEmpty()) {
                b.protocol = "CAN";
            }
        }
        return b;
    }

    // ===================== JSON DDT4All =====================

    /**
     * Definicao JSON do DDT4All (ecu.zip convertido). So mapeia atuadores
     * se a estrutura conferir EXATAMENTE com a V42 conhecida: ecuname
     * V42_2A, AutoIdent Vdiag 04 e 06 (fornecedor PIV, software 002A),
     * CAN 7E0/7E8, sessao estendida 10C0, sessao padrao 1081,
     * TesterPresent 3E01 e pedido Output Control 30xxxx com listas de
     * comando/atuadores/status nos valores esperados. Qualquer desvio
     * vira bloqueio explicito; nenhum byte e adaptado no chute.
     */
    private static Builder parseJson(byte[] data, String fileName,
                                     String innerName, String sha)
            throws Exception {
        String text = new String(data, StandardCharsets.UTF_8);
        Map<String, Object> root = MiniJson.asMap(MiniJson.parse(text));
        if (root == null) {
            throw new IOException("JSON inválido.");
        }
        Builder b = new Builder();
        b.fileName = fileName;
        b.innerFileName = innerName;
        b.sha256 = sha;
        b.format = "JSON DDT4All";
        b.jsonOutputControl = true;

        b.targetName = MiniJson.asString(root.get("ecuname")).trim();
        if (!b.targetName.toUpperCase(Locale.US).matches("V42_2A(_.*)?")) {
            b.jsonBlockers.add("central incompatível: " + b.targetName);
        }
        String meta = normalize(fileName + " " + innerName);
        b.exampleOnly = meta.contains("exemplo") || meta.contains("ficticio");
        if (b.exampleOnly) {
            b.jsonBlockers.add("exemplo fictício");
        }

        boolean diag4 = false;
        boolean diag6 = false;
        List<Object> idents = MiniJson.asList(root.get("autoidents"));
        if (idents != null) {
            for (Object o : idents) {
                Map<String, Object> id = MiniJson.asMap(o);
                if (id == null) continue;
                String diag = MiniJson.asString(id.get("diagversion")).trim();
                String supplier = MiniJson.asString(id.get("supplier")).trim();
                String soft = MiniJson.asString(id.get("soft")).trim();
                String version = MiniJson.asString(id.get("version")).trim();
                if (b.autoIdent.size() < 6) {
                    b.autoIdent.add("Vdiag " + diag + " " + supplier
                            + " soft " + soft + " versao " + version);
                }
                if (!diag.isEmpty() && !supplier.isEmpty()
                        && !soft.isEmpty() && !version.isEmpty()) {
                    b.autoIdents.add(new AutoIdent(diag, supplier,
                            soft, version));
                }
                if ("PIV".equalsIgnoreCase(supplier)
                        && "002A".equalsIgnoreCase(soft)) {
                    if ("4".equals(diag) || "04".equals(diag)) diag4 = true;
                    if ("6".equals(diag) || "06".equals(diag)) diag6 = true;
                }
            }
        }
        if (!diag4 || !diag6) {
            b.jsonBlockers.add("identificação incompatível");
        }

        Map<String, Object> obd = MiniJson.asMap(root.get("obd"));
        if (obd == null) {
            b.jsonBlockers.add("transporte ausente");
        } else {
            b.protocol = MiniJson.asString(obd.get("protocol")).trim();
            b.canSendId = normalizeId(MiniJson.asString(obd.get("send_id")));
            b.canReceiveId = normalizeId(
                    MiniJson.asString(obd.get("recv_id")));
            b.functionalAddress = MiniJson.asString(
                    obd.get("funcaddr")).trim();
            String funcName = MiniJson.asString(obd.get("funcname")).trim();
            if (!"CAN".equalsIgnoreCase(b.protocol)
                    || !"7E0".equals(b.canSendId)
                    || !"7E8".equals(b.canReceiveId)
                    || !"7A".equalsIgnoreCase(b.functionalAddress)
                    || !"ECM".equalsIgnoreCase(funcName)) {
                b.jsonBlockers.add("transporte incompatível: " + b.protocol
                        + " " + b.canSendId + "/" + b.canReceiveId);
            }
            // O campo baudrate deste JSON (10400) nao e velocidade CAN;
            // nao e usado como tal. O transporte ELM usa ISO 15765-4
            // CAN 11 bits/500 kbit/s (ATSP6), padrao Renault desta rede.
            b.transportNote = "CAN 7E0/7E8";
        }

        List<Object> reqs = MiniJson.asList(root.get("requests"));
        if (reqs != null) {
            for (Object o : reqs) {
                Map<String, Object> r = MiniJson.asMap(o);
                if (r == null) continue;
                String name = MiniJson.asString(r.get("name")).trim();
                if (name.isEmpty()) continue;
                boolean sendItems = MiniJson.asMap(
                        r.get("sendbyte_dataitems")) != null;
                b.requests.put(name, new RequestDef(name,
                        normalizeHex(MiniJson.asString(r.get("sentbytes"))),
                        normalizeHex(MiniJson.asString(r.get("replybytes"))),
                        MiniJson.asInt(r.get("minbytes")),
                        MiniJson.asBoolean(r.get("manualsend")),
                        sendItems));
            }
        }

        b.jsonSession = requireJsonRequest(b, reqs,
                "StartDiagnosticSession.ExtendedDiagnostic",
                "10C0", "50C0", true);
        b.jsonDefaultSession = requireJsonRequest(b, reqs,
                "StartDiagnosticSession.Default", "1081", "5081", true);
        b.jsonTesterPresent = requireJsonRequest(b, reqs,
                "TesterPresent.WithResponse", "3E01", "7E", false);

        b.jsonIdentification = requireIdentification(b, reqs,
                MiniJson.asMap(root.get("data")));

        Map<String, Object> output = findJsonRequest(reqs, "Output Control");
        if (output == null) {
            b.jsonBlockers.add("Output Control ausente");
        } else {
            String sent = normalizeHex(
                    MiniJson.asString(output.get("sentbytes")));
            String reply = normalizeHex(
                    MiniJson.asString(output.get("replybytes")));
            if (!"300000".equals(sent) || !"700000".equals(reply)
                    || !MiniJson.asBoolean(output.get("manualsend"))) {
                b.jsonBlockers.add("Output Control incompatível: "
                        + sent + "/" + reply);
            }
            List<Object> deny = MiniJson.asList(output.get("deny_sds"));
            boolean deniesNoSession = false;
            if (deny != null) {
                for (Object d : deny) {
                    if ("nosds".equalsIgnoreCase(
                            MiniJson.asString(d).trim())) {
                        deniesNoSession = true;
                    }
                }
            }
            if (!deniesNoSession) {
                b.jsonBlockers.add("sessão não confirmada");
            }
            checkFirstByte(b, output, "sendbyte_dataitems",
                    "Output Temporary Control List", 2);
            checkFirstByte(b, output, "sendbyte_dataitems",
                    "Output Control Command", 3);
            checkFirstByte(b, output, "receivebyte_dataitems",
                    "Output Temporary Control List-answer", 2);
            checkFirstByte(b, output, "receivebyte_dataitems",
                    "Output Control Status", 3);
        }

        Map<String, Object> dataMap = MiniJson.asMap(root.get("data"));
        // (dataMap tambem usado na conferencia da identificacao acima)
        checkList(b, dataMap, "Output Control Command",
                new String[][]{{"0", "Start Temporary"},
                        {"1", "Status"}, {"17", "Stop"}});
        checkList(b, dataMap, "Output Control Status",
                new String[][]{{"1", "Running"}, {"2", "Stopped"},
                        {"17", "Manually Stopped"},
                        {"18", "Stopped abnormally"},
                        {"32", "Conditions not fulfilled"},
                        {"34", "Uncoherent tool request"}});
        Object[][] actuators = {
                {RealTest.THROTTLE, 1, "Electronic throttle (gasoline)"},
                {RealTest.FUEL_PUMP, 2, "Relay fuel pump"},
                {RealTest.FAN_LOW, 3, "Relay Fan 1"},
                {RealTest.FAN_HIGH, 4, "Relay Fan 2"},
                {RealTest.CANISTER, 32, "Canister drain valve"},
                {RealTest.INJECTOR_1, 53, "Fuel injector 1"},
                {RealTest.INJECTOR_2, 54, "Fuel injector 2"},
                {RealTest.INJECTOR_3, 55, "Fuel injector 3"},
                {RealTest.INJECTOR_4, 56, "Fuel injector 4"},
                {RealTest.AC_RELAY, 39, "Relay Cilm AC out"},
                {RealTest.PTC_1, 68, "PTC Body heater relay 1"},
                {RealTest.PTC_2, 69, "PTC Body heater relay 2"},
                {RealTest.PTC_3, 70, "PTC Body heater relay 3"}};
        Map<String, String> actuatorList = jsonList(dataMap,
                "Output Temporary Control List");
        Map<String, String> answerList = jsonList(dataMap,
                "Output Temporary Control List-answer");
        for (Object[] a : actuators) {
            RealTest test = (RealTest) a[0];
            int id = (Integer) a[1];
            String label = (String) a[2];
            b.jsonActuatorIds.put(test, id);
            if (!label.equalsIgnoreCase(actuatorList.get(
                    String.valueOf(id)))
                    || !label.equalsIgnoreCase(answerList.get(
                            String.valueOf(id)))) {
                b.jsonBlockers.add("atuador " + id + " incompatível");
            }
        }

        b.v42Compatible = b.jsonBlockers.isEmpty();
        b.compatibilityNote = b.v42Compatible
                ? "V42_2A"
                : "incompatível: " + join(b.jsonBlockers, "; ");
        return b;
    }

    private static Map<String, Object> findJsonRequest(List<Object> reqs,
                                                       String name) {
        if (reqs == null) return null;
        for (Object o : reqs) {
            Map<String, Object> r = MiniJson.asMap(o);
            if (r != null && name.equals(
                    MiniJson.asString(r.get("name")).trim())) {
                return r;
            }
        }
        return null;
    }

    private static RequestDef requireJsonRequest(Builder b,
            List<Object> reqs, String name, String sent, String reply,
            boolean manual) {
        Map<String, Object> r = findJsonRequest(reqs, name);
        if (r == null) {
            b.jsonBlockers.add("pedido ausente: " + name);
            return null;
        }
        String actualSent = normalizeHex(
                MiniJson.asString(r.get("sentbytes")));
        String actualReply = normalizeHex(
                MiniJson.asString(r.get("replybytes")));
        if (!sent.equals(actualSent) || !reply.equals(actualReply)
                || (manual && !MiniJson.asBoolean(r.get("manualsend")))) {
            b.jsonBlockers.add("pedido incompatível: " + name
                    + " (" + actualSent + "/" + actualReply + ")");
            return null;
        }
        return new RequestDef(name, sent, reply,
                MiniJson.asInt(r.get("minbytes")), manual, false);
    }

    private static void checkFirstByte(Builder b,
            Map<String, Object> request, String section, String item,
            int expected) {
        Map<String, Object> items = MiniJson.asMap(request.get(section));
        Map<String, Object> entry = items == null ? null
                : MiniJson.asMap(items.get(item));
        int actual = entry == null ? -1
                : MiniJson.asInt(entry.get("firstbyte"));
        if (actual != expected) {
            b.jsonBlockers.add("campo incompatível: " + item);
        }
    }

    private static Map<String, String> jsonList(
            Map<String, Object> dataMap, String name) {
        Map<String, String> out = new LinkedHashMap<>();
        if (dataMap == null) return out;
        Map<String, Object> entry = MiniJson.asMap(dataMap.get(name));
        Map<String, Object> lists = entry == null ? null
                : MiniJson.asMap(entry.get("lists"));
        if (lists == null) return out;
        for (Map.Entry<String, Object> e : lists.entrySet()) {
            out.put(e.getKey().trim(),
                    MiniJson.asString(e.getValue()).trim());
        }
        return out;
    }

    private static void checkList(Builder b, Map<String, Object> dataMap,
                                  String name, String[][] expected) {
        Map<String, String> actual = jsonList(dataMap, name);
        for (String[] pair : expected) {
            if (!pair[1].equalsIgnoreCase(actual.get(pair[0]))) {
                b.jsonBlockers.add("lista incompatível: " + name);
            }
        }
    }

    /**
     * Pedido de identificacao somente leitura da definicao. So aceita se
     * conferir exatamente: DataRead.Identification.RenaultR2 2180 ->
     * 6180, minbytes 26, diagversion no byte 8, supplier ASCII de
     * 3 bytes no byte 9, software de 2 bytes no byte 17 e
     * version/edition de 2 bytes no byte 19 (bytes 1-indexados).
     */
    private static RequestDef requireIdentification(Builder b,
            List<Object> reqs, Map<String, Object> dataMap) {
        String name = "DataRead.Identification.RenaultR2";
        Map<String, Object> r = findJsonRequest(reqs, name);
        if (r == null) {
            b.jsonBlockers.add("identificação ausente");
            return null;
        }
        String sent = normalizeHex(MiniJson.asString(r.get("sentbytes")));
        String reply = normalizeHex(MiniJson.asString(r.get("replybytes")));
        int minBytes = MiniJson.asInt(r.get("minbytes"));
        boolean ok = "2180".equals(sent) && "6180".equals(reply)
                && minBytes == 26;
        if (!ok) {
            b.jsonBlockers.add("identificação incompatível: "
                    + sent + "/" + reply);
        }
        checkFirstByte(b, r, "receivebyte_dataitems",
                "DiagnosticIdentificationCode", 8);
        checkFirstByte(b, r, "receivebyte_dataitems",
                "SupplierNumber.ITG", 9);
        checkFirstByte(b, r, "receivebyte_dataitems",
                "SoftwareNumber", 17);
        checkFirstByte(b, r, "receivebyte_dataitems",
                "EditionNumber", 19);
        checkDataShape(b, dataMap, "SupplierNumber.ITG", 3, true);
        checkDataShape(b, dataMap, "SoftwareNumber", 2, false);
        checkDataShape(b, dataMap, "EditionNumber", 2, false);
        if (!ok) return null;
        return new RequestDef(name, sent, reply, minBytes, false, false);
    }

    private static void checkDataShape(Builder b,
            Map<String, Object> dataMap, String name, int bytesCount,
            boolean ascii) {
        Map<String, Object> entry = dataMap == null ? null
                : MiniJson.asMap(dataMap.get(name));
        if (entry == null
                || MiniJson.asInt(entry.get("bytescount")) != bytesCount
                || (ascii && !MiniJson.asBoolean(entry.get("bytesascii")))) {
            b.jsonBlockers.add("dado incompatível: " + name);
        }
    }

    /**
     * Decodifica a resposta 6180 (26 bytes) da identificacao.
     * Aceita hex continuo, bytes separados, linhas numeradas do ELM327
     * e quadros CAN 7E8 com PCI ISO-TP (10 xx / 2x). Retorna null se
     * nao der para decodificar com confianca.
     */
    public static EcuIdentification parseIdentification(String response) {
        return parseIdentification(response, null);
    }

    /**
     * Identificacao amarrada ao endereco esperado. Com cabecalho
     * KWP (comprimento F1 <origem> 6180...) a origem tem de ser o
     * modulo pedido; em CAN o quadro tem de vir de 7E8. Resposta
     * generica/sem origem compativel nao libera atuador.
     */
    public static EcuIdentification parseIdentification(String response,
                                                        String address) {
        if (address != null && !address.isEmpty()
                && !hasExpectedSource(response, address)) {
            return null;
        }
        byte[] payload = extractPayload6180(response);
        if (payload == null || payload.length < 26) return null;
        int diag = payload[7] & 0xFF;
        String supplier = ascii(payload, 8, 3);
        String software = hexBytes(payload, 16, 2);
        String version = hexBytes(payload, 18, 2);
        if (supplier == null) return null;
        return new EcuIdentification(diag, supplier, software, version);
    }

    static boolean hasExpectedSource(String response, String address) {
        if (response == null || address == null) return false;
        String expected = address.toUpperCase(Locale.US).trim();
        String upper = response.toUpperCase(Locale.US);
        if ("7E8".equals(expected)) {
            return upper.contains("7E8");
        }
        String hex = normalizeHex(upper);
        int at = hex.indexOf("6180");
        if (at < 0) return false;
        // Sem cabecalho (ATH0): a inicializacao ja foi enderecada
        // ao modulo; aceita somente se nao houver F1<outra origem>.
        int f1 = hex.lastIndexOf("F1", at);
        if (f1 < 0 || f1 + 4 > at) return true;
        return expected.equals(hex.substring(f1 + 2, f1 + 4));
    }

    private static byte[] extractPayload6180(String response) {
        if (response == null) return null;
        String upper = response.toUpperCase(Locale.US);
        if (upper.contains("NO DATA") || upper.contains("UNABLE")
                || upper.contains("ERROR") || upper.contains("7F21")) {
            return null;
        }
        // Quadros CAN com cabecalho: remontar tirando id e PCI.
        if (upper.contains("7E8")) {
            StringBuilder frames = new StringBuilder();
            for (String line : upper.split("[\\r\\n]+")) {
                String hex = normalizeHex(line);
                int at = hex.indexOf("7E8");
                if (at < 0) continue;
                String frame = hex.substring(at + 3);
                if (frame.length() < 2) continue;
                int pci = Integer.parseInt(frame.substring(0, 2), 16);
                if ((pci & 0xF0) == 0x10) {
                    // Primeiro quadro: 10 <comprimento> <dados...>
                    if (frame.length() >= 4) frames.append(frame.substring(4));
                } else if ((pci & 0xF0) == 0x20) {
                    // Quadros seguintes: 2x <dados...>
                    frames.append(frame.substring(2));
                } else if ((pci & 0xF0) == 0x00) {
                    frames.append(frame.substring(2));
                }
            }
            byte[] payload = hexToBytes(frames.toString());
            if (payload != null && payload.length >= 2
                    && (payload[0] & 0xFF) == 0x61
                    && (payload[1] & 0xFF) == 0x80) {
                return payload;
            }
            return null;
        }
        // Hex continuo / separado / linhas numeradas "0: ...".
        StringBuilder cleaned = new StringBuilder();
        for (String line : upper.split("[\\r\\n]+")) {
            String l = line.trim().replaceFirst("^[0-9A-F]+\\s*:\\s*", "");
            cleaned.append(normalizeHex(l));
        }
        String hex = cleaned.toString();
        int at = hex.indexOf("6180");
        if (at < 0) return null;
        return hexToBytes(hex.substring(at));
    }

    private static byte[] hexToBytes(String hex) {
        if (hex == null || hex.length() < 2 || hex.length() % 2 != 0) {
            return null;
        }
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            try {
                out[i] = (byte) Integer.parseInt(
                        hex.substring(i * 2, i * 2 + 2), 16);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return out;
    }

    private static String ascii(byte[] data, int offset, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            int c = data[offset + i] & 0xFF;
            if (c < 0x20 || c > 0x7E) return null;
            sb.append((char) c);
        }
        return sb.toString().trim();
    }

    private static String hexBytes(byte[] data, int offset, int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append(String.format(Locale.US, "%02X",
                    data[offset + i] & 0xFF));
        }
        return sb.toString();
    }

    /**
     * A ECU real so libera atuador se a identidade lida bater com uma
     * entrada AutoIdent da definicao E for Vdiag 04 ou 06, fornecedor
     * PIV e software 002A. Nome de arquivo nao basta.
     */
    public boolean identificationMatches(EcuIdentification id) {
        if (id == null) return false;
        if (id.diagVersion != 4 && id.diagVersion != 6) return false;
        if (!"PIV".equalsIgnoreCase(id.supplier)) return false;
        if (!"002A".equalsIgnoreCase(id.software)) return false;
        for (AutoIdent a : autoIdents) {
            int diag;
            try { diag = Integer.parseInt(a.diagVersion.trim()); }
            catch (NumberFormatException e) { continue; }
            if (diag == id.diagVersion
                    && a.supplier.equalsIgnoreCase(id.supplier)
                    && a.software.equalsIgnoreCase(id.software)
                    && a.version.equalsIgnoreCase(id.version)) {
                return true;
            }
        }
        return false;
    }

    /** Significado do byte de status do Output Control (lista do JSON). */
    public static String outputControlStatusText(int status) {
        switch (status) {
            case 1: return "Em execução";
            case 2: return "Parado";
            case 17: return "Parado";
            case 18: return "Parada anormal";
            case 32: return "Condições não atendidas";
            case 34: return "Pedido inválido";
            default: return "Status " + status;
        }
    }

    /**
     * Extrai o status de uma resposta Output Control (70 <id> <status>),
     * com ou sem cabecalho CAN/comprimento do ELM327. -1 se nao houver.
     */
    public static int parseOutputControlStatus(String response,
                                               int actuatorId) {
        String hex = normalizeHex(response);
        String needle = String.format(Locale.US, "70%02X", actuatorId);
        int at = hex.indexOf(needle);
        if (at < 0 || at + needle.length() + 2 > hex.length()) return -1;
        try {
            return Integer.parseInt(
                    hex.substring(at + needle.length(),
                            at + needle.length() + 2), 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Resposta negativa KWP/UDS para o servico informado (7F <servico>). */
    public static boolean isNegativeResponse(String response,
                                             String serviceHex) {
        String hex = normalizeHex(response);
        return hex.contains("7F" + serviceHex.toUpperCase(Locale.US));
    }

    // ===================== Mapeamento =====================

    private Map<RealTest, TestPlan> buildPlans(Builder b) {
        Map<RealTest, TestPlan> out = new LinkedHashMap<>();
        if (b.jsonOutputControl) {
            for (Map.Entry<RealTest, Integer> e
                    : b.jsonActuatorIds.entrySet()) {
                out.put(e.getKey(), buildJsonPlan(b, e.getKey(),
                        e.getValue()));
            }
            return out;
        }
        for (RealTest test : RealTest.values()) {
            TestPlan plan = buildPlan(b, test);
            if (plan != null) out.put(test, plan);
        }
        return out;
    }

    private TestPlan buildJsonPlan(Builder b, RealTest test, int id) {
        String idHex = String.format(Locale.US, "%02X", id);
        List<SequenceStep> steps = new ArrayList<>();
        steps.add(new SequenceStep(new RequestDef(
                "Output Control Start Temporary (" + test.title + ")",
                "30" + idHex + "00", "70" + idHex, 3, true, false), 0));
        steps.add(new SequenceStep(new RequestDef(
                "Output Control Status (" + test.title + ")",
                "30" + idHex + "01", "70" + idHex, 3, true, false), 0));
        List<RequestDef> stops = new ArrayList<>();
        stops.add(new RequestDef(
                "Output Control Stop (" + test.title + ")",
                "30" + idHex + "11", "70" + idHex, 3, true, false));
        List<String> blockers = new ArrayList<>(b.jsonBlockers);
        if (b.jsonSession == null || b.jsonDefaultSession == null
                || b.jsonTesterPresent == null
                || b.jsonIdentification == null) {
            blockers.add("identificação/sessão incompatível");
        }
        return new TestPlan(test,
                "Output Control " + id,
                steps, stops, blockers, id, b.jsonIdentification,
                b.jsonSession, b.jsonTesterPresent,
                b.jsonDefaultSession);
    }

    private TestPlan buildPlan(Builder b, RealTest test) {
        // 1) Botão de tela com sequência completa tem prioridade.
        String bestButton = null;
        List<String[]> bestSends = null;
        for (Map.Entry<String, List<String[]>> e : b.buttons.entrySet()) {
            if (matches(test, e.getKey())) {
                bestButton = e.getKey();
                bestSends = e.getValue();
                break;
            }
        }
        List<SequenceStep> steps = new ArrayList<>();
        List<RequestDef> stops = new ArrayList<>();
        String source = "";
        if (bestSends != null) {
            source = bestButton;
            for (String[] send : bestSends) {
                RequestDef req = b.requests.get(send[0]);
                if (req == null) continue;
                long delay = parseLong(send[1], 0);
                if (isStopName(req.name) && !steps.isEmpty()) {
                    stops.add(req);
                } else {
                    steps.add(new SequenceStep(req, delay));
                }
            }
        }
        // 2) Pedido avulso reconhecível.
        if (steps.isEmpty()) {
            for (RequestDef req : b.requests.values()) {
                if (matches(test, req.name) && !isStopName(req.name)) {
                    steps.add(new SequenceStep(req, 0));
                    source = req.name;
                    break;
                }
            }
            for (RequestDef req : b.requests.values()) {
                if (matches(test, req.name) && isStopName(req.name)) {
                    stops.add(req);
                }
            }
        }
        if (steps.isEmpty()) return null;

        List<String> blockers = new ArrayList<>();
        if (b.exampleOnly) {
            blockers.add("exemplo fictício");
        }
        if (!b.v42Compatible) {
            blockers.add("central não verificada");
        }
        // Plano XML importado nao traz identificacao 2180/6180
        // conferida; nenhum atuador e liberado sem ela.
        blockers.add("identificação 6180 ausente");
        for (SequenceStep s : steps) {
            if (!isValidHex(s.request.sentBytes)) {
                blockers.add("pedido incompleto: " + s.request.name);
            }
            if (s.request.hasSendDataItems) {
                blockers.add("valor ausente: " + s.request.name);
            }
            String service = s.request.sentBytes.length() >= 2
                    ? s.request.sentBytes.substring(0, 2) : "";
            if (service.equals("27") || service.equals("2E")
                    || service.equals("3B") || service.equals("34")
                    || service.equals("36") || service.equals("37")) {
                blockers.add("serviço não permitido: " + service);
            }
        }
        String transportBlocker = transportBlocker(b);
        if (transportBlocker != null) blockers.add(transportBlocker);
        return new TestPlan(test, source, steps, stops, blockers);
    }

    private String transportBlocker(Builder b) {
        if (!b.elmInitCommands.isEmpty()) return null;
        String p = normalize(b.protocol);
        if (p.contains("can")) {
            if (b.canSendId.isEmpty() || b.canReceiveId.isEmpty()) {
                return "IDs CAN ausentes";
            }
            if (b.baudrate.isEmpty()) {
                return "velocidade CAN ausente";
            }
            return null;
        }
        if (p.contains("kwp") || p.contains("iso")) {
            return "transporte incompleto: " + b.protocol;
        }
        return "transporte não identificado";
    }

    static boolean matches(RealTest test, String rawName) {
        String n = " " + normalize(rawName).replace('_', ' ')
                .replace('.', ' ').replace('-', ' ') + " ";
        String compact = n.replace(" ", "");
        if (compact.contains(test.workshopCode.toLowerCase(Locale.US))) {
            return true;
        }
        switch (test) {
            case INJECTOR_1: return injector(n, 1);
            case INJECTOR_2: return injector(n, 2);
            case INJECTOR_3: return injector(n, 3);
            case INJECTOR_4: return injector(n, 4);
            case FUEL_PUMP:
                return containsAny(n, "fuel pump", "pompe carburant",
                        "pompe essence", "bomba combustivel", "bomba de combustivel");
            case CANISTER:
                return containsAny(n, "canister", "purge", "evap",
                        "degazage", "cânister");
            case THROTTLE:
                return containsAny(n, "throttle", "papillon", "borboleta",
                        "boitier papillon");
            case FAN_LOW:
                return fan(n) && containsAny(n, "low", "petite", "baixa",
                        "lenta", "gmv1", "fan1", "vitesse 1");
            case FAN_HIGH:
                return fan(n) && containsAny(n, "high", "grande", "alta",
                        "rapida", "gmv2", "fan2", "vitesse 2");
            default: return false;
        }
    }

    private static boolean injector(String n, int cyl) {
        boolean inj = containsAny(n, "injector", "injecteur", "injetor",
                "bico");
        if (!inj) return false;
        return n.contains(" " + cyl + " ") || n.contains("cyl" + cyl)
                || n.contains("cylindre " + cyl)
                || n.contains("cilindro " + cyl)
                || n.contains("injecteur " + cyl)
                || n.contains("injector " + cyl)
                || n.contains("injetor " + cyl)
                || n.contains("bico " + cyl);
    }

    private static boolean fan(String n) {
        return containsAny(n, "fan", "gmv", "ventilateur", "ventoinha",
                "cooling fan", "groupe motoventilateur");
    }

    private static boolean isStopName(String name) {
        String n = normalize(name);
        return containsAny(n, "stop", "arret", "parar", "desligar",
                "fin test", "end test", "retour", "off");
    }

    // ===================== Utilidades =====================

    private static final class Builder {
        String fileName = "";
        String innerFileName = "";
        String sha256 = "";
        String targetName = "";
        String protocol = "";
        String baudrate = "";
        String canSendId = "";
        String canReceiveId = "";
        String functionalAddress = "";
        String format = "XML DDT2000";
        String transportNote = "";
        boolean jsonOutputControl;
        List<String> jsonBlockers = new ArrayList<>();
        Map<RealTest, Integer> jsonActuatorIds = new LinkedHashMap<>();
        RequestDef jsonSession;
        RequestDef jsonTesterPresent;
        RequestDef jsonDefaultSession;
        boolean exampleOnly;
        boolean builtIn;
        String planSource = "";
        boolean v42Compatible;
        String compatibilityNote = "";
        final List<String> elmInitCommands = new ArrayList<>();
        final List<String> autoIdent = new ArrayList<>();
        final List<AutoIdent> autoIdents = new ArrayList<>();
        RequestDef jsonIdentification;
        final Map<String, RequestDef> requests = new LinkedHashMap<>();
        final Map<String, List<String[]>> buttons = new LinkedHashMap<>();

        int mappedCount() {
            if (jsonOutputControl) return jsonActuatorIds.size();
            int n = 0;
            for (RealTest t : RealTest.values()) {
                for (String name : requests.keySet()) {
                    if (matches(t, name)) { n++; break; }
                }
            }
            return n;
        }
    }

    private static void captureTransport(Builder b, String tag,
                                         String attr, String value) {
        if (value == null) return;
        String key = normalize(tag + " " + attr).replace(" ", "");
        String v = value.trim();
        if (v.isEmpty() || v.length() > 40) return;
        if (key.contains("baud")) {
            if (b.baudrate.isEmpty()) b.baudrate = v;
        } else if (key.contains("protocol")) {
            if (b.protocol.isEmpty()) b.protocol = v;
        } else if ((key.contains("send") || key.contains("transmit")
                || key.contains("tx")) && key.contains("can")) {
            if (b.canSendId.isEmpty()) b.canSendId = normalizeId(v);
        } else if ((key.contains("receive") || key.contains("recv")
                || key.contains("rx")) && key.contains("can")) {
            if (b.canReceiveId.isEmpty()) b.canReceiveId = normalizeId(v);
        } else if (key.contains("functional") && key.contains("address")) {
            if (b.functionalAddress.isEmpty()) b.functionalAddress = v;
        } else if (key.equals("canaddress") || key.equals("addresscan")) {
            if (b.canSendId.isEmpty()) b.canSendId = normalizeId(v);
        }
    }

    private static String normalizeId(String v) {
        String s = v.trim().toUpperCase(Locale.US).replace("0X", "")
                .replace(" ", "");
        if (s.matches("[0-9A-F]{1,8}")) return s;
        try {
            long n = Long.parseLong(v.trim());
            return Long.toHexString(n).toUpperCase(Locale.US);
        } catch (NumberFormatException e) {
            return "";
        }
    }

    private static void setFeature(DocumentBuilderFactory f, String name,
                                   boolean value) {
        try { f.setFeature(name, value); } catch (Exception ignored) {}
    }

    private static boolean isZip(byte[] data) {
        return data.length > 4 && data[0] == 'P' && data[1] == 'K'
                && data[2] == 3 && data[3] == 4;
    }

    private static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int read;
        while ((read = in.read(buf)) >= 0) {
            if (read == 0) continue;
            if (out.size() + read > max) {
                throw new IOException("Arquivo grande demais.");
            }
            out.write(buf, 0, read);
        }
        return out.toByteArray();
    }

    private static String sha256(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte x : digest) sb.append(String.format(Locale.US, "%02x", x));
        return sb.toString();
    }

    private static String firstAttr(Element e, String... names) {
        for (String name : names) {
            if (e.hasAttribute(name)) {
                String v = e.getAttribute(name);
                if (v != null && !v.trim().isEmpty()) return v.trim();
            }
        }
        return "";
    }

    private static String childText(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0) return "";
        return nodes.item(0).getTextContent();
    }

    private static String text(Element e) {
        String t = e.getTextContent();
        return t == null ? "" : t.trim();
    }

    static String normalizeHex(String s) {
        if (s == null) return "";
        return stripStatusLines(s)
                .replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.US);
    }

    /** Linhas de status nao viram hex espurio (SEARCHING etc.). */
    static String stripStatusLines(String response) {
        if (response == null) return "";
        StringBuilder out = new StringBuilder();
        for (String line : response.toUpperCase(Locale.US)
                .split("[\\r\\n|]+")) {
            String t = line.trim();
            if (t.isEmpty() || t.contains("SEARCHING")
                    || t.contains("BUS INIT") || t.contains("STOPPED")
                    || t.contains("BUFFER FULL")
                    || t.contains("NO DATA")
                    || t.contains("CAN ERROR")
                    || t.contains("UNABLE")) {
                continue;
            }
            out.append(t).append('\n');
        }
        return out.toString();
    }

    static boolean isValidHex(String s) {
        return s != null && s.length() >= 2 && s.length() % 2 == 0
                && s.matches("[0-9A-F]+");
    }

    private static int parseInt(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); }
        catch (Exception e) { return fallback; }
    }

    private static long parseLong(String s, long fallback) {
        try { return Long.parseLong(s.trim()); }
        catch (Exception e) { return fallback; }
    }

    static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.US);
    }

    private static boolean containsToken(String text, String token) {
        return (" " + text.replaceAll("[^a-z0-9]+", " ") + " ")
                .contains(" " + token + " ")
                || text.replaceAll("[^a-z0-9]+", "").contains(token);
    }

    private static String findVdiag(String meta) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("vdiag[^0-9]{0,12}([0-9]{2})").matcher(meta);
        return m.find() ? m.group(1) : "";
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(normalize(needle))) return true;
        }
        return false;
    }

    private static String join(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String item : items) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(item);
        }
        return sb.toString();
    }
}
