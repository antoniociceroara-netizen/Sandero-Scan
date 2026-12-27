package br.com.antonio.sanderoatuadores;

import java.util.List;

public final class ObdParserTest {
    private static int checks;

    public static void main(String[] args) {
        testMileageFixes();
        testChartSeries();
        check("123456 km".replaceAll("[^0-9]", "").equals(
                V42SensorCatalog.decode(V42SensorCatalog.byDid("2006"),
                        "62 20 06 01 E2 40").replaceAll("[^0-9]", "")),
                "odometro V42");
        java.util.Set<Integer> sp = ObdParser.supportedPids("41 00 BE 3E B8 11", 0);
        check(sp.contains(0x0C) && sp.contains(0x20) && !sp.contains(0x02),
                "pids suportados");
        check(ObdParser.supportedPids("NO DATA", 0) == null, "pids sem dados");
        close(ObdParser.pidValue("410C1AF8", 0x0C), 1726.0, "rpm");
        close(ObdParser.pidValue("41 0D 3C", 0x0D), 60.0, "velocidade");
        close(ObdParser.pidValue("410578", 0x05), 80.0, "temperatura motor");
        close(ObdParser.pidValue("411180", 0x11), 50.196, "borboleta");
        close(ObdParser.pidValue("410680", 0x06), 0.0, "ajuste curto");
        close(ObdParser.pidValue("414236B0", 0x42), 14.0, "tensao modulo");
        check(ObdParser.pidValue("NO DATA", 0x0C) == null, "no data");

        List<String> can = ObdParser.dtcs("43010335", 0x03);
        check(can.size() == 1 && can.get(0).equals("P0335"), "dtc CAN com contagem: " + can);

        List<String> kline = ObdParser.dtcs("4303350000", 0x03);
        check(kline.size() == 1 && kline.get(0).equals("P0335"), "dtc K-line: " + kline);

        List<String> pending = ObdParser.dtcs("47010301", 0x07);
        check(pending.size() == 1 && pending.get(0).equals("P0301"), "dtc pendente: " + pending);

        check(ObdParser.dtcs("4300", 0x03).isEmpty(), "sem dtc");
        check(ObdParser.decodeDtc(0x03, 0x51).equals("P0351"), "decode bobina");
        check(ObdParser.isNoData("UNABLE TO CONNECT"), "unable");
        check(ActuatorCatalog.ALL.length == 6, "catalogo com 6 atuadores");
        for (ActuatorCatalog.Actuator a : ActuatorCatalog.ALL) {
            check(a.steps.length >= 2, "etapas de " + a.title);
            check(a.checklist.length >= 3, "checklist de " + a.title);
        }

        // Sessao de teste: fluxo completo da simulacao
        TestSession session = new TestSession(TestSession.Mode.SIMULATION, 4);
        check(session.state() == TestSession.State.IDLE, "sessao inicia idle");
        session.prepare();
        session.readyForConfirmation();
        check(session.state() == TestSession.State.WAITING_CONFIRMATION,
                "aguardando confirmacao");
        session.confirmAndStart();
        session.advanceTo(0.30);
        check(session.currentStep() == 1, "etapa pelo progresso");
        session.advanceTo(0.10); // progresso nunca volta
        check(session.progress() == 0.30, "progresso monotono");
        session.advanceTo(1.0);
        check(session.state() == TestSession.State.DONE, "sessao concluida");
        // Sessao real e proibida sem comando documentado
        boolean realBlocked = false;
        try { new TestSession(TestSession.Mode.REAL, 4); }
        catch (IllegalStateException e) { realBlocked = true; }
        check(realBlocked, "sessao real bloqueada");
        // Transicao invalida e recusada
        TestSession s2 = new TestSession(TestSession.Mode.SIMULATION, 2);
        boolean invalid = false;
        try { s2.confirmAndStart(); } catch (IllegalStateException e) { invalid = true; }
        check(invalid, "confirmar sem preparar e invalido");
        s2.prepare(); s2.cancel();
        check(s2.state() == TestSession.State.IDLE, "cancelar volta ao inicio");

        // Cilindros: sem leitura = sem dados, nunca OK chutado
        CylinderStatus.Result noData = CylinderStatus.fromDtcs(null, null);
        check(!noData.hasData
                && noData.cylinders[0] == CylinderStatus.State.NO_DATA,
                "cilindro sem dados");
        CylinderStatus.Result mixed = CylinderStatus.fromDtcs(
                java.util.Arrays.asList("P0302"),
                java.util.Arrays.asList("P0300", "P0304"));
        check(mixed.cylinders[0] == CylinderStatus.State.OK, "cil 1 sem falha");
        check(mixed.cylinders[1] == CylinderStatus.State.CONFIRMED, "cil 2 confirmada");
        check(mixed.cylinders[3] == CylinderStatus.State.PENDING, "cil 4 pendente");
        check(mixed.genericMisfire, "P0300 generico");
        CylinderStatus.Result clean = CylinderStatus.fromDtcs(
                java.util.Collections.emptyList(),
                java.util.Collections.emptyList());
        check(clean.hasData && !clean.genericMisfire
                && clean.cylinders[2] == CylinderStatus.State.OK, "leitura limpa");


        // Novos PIDs: sonda pos-catalisador e pedal
        close(ObdParser.pidValue("411580", 0x15), 0.64, "sonda B1S2");
        close(ObdParser.pidValue("414980", 0x49), 50.196, "pedal");
        close(ObdParser.pidValue("414A80", 0x4A), 50.196, "pedal E");
        close(ObdParser.pidValue("414580", 0x45), 50.196, "borboleta relativa");
        close(ObdParser.pidValue("414C80", 0x4C), 50.196, "borboleta comandada");
        close(ObdParser.pidValue("413365", 0x33), 101.0, "barometrica");
        close(ObdParser.pidValue("411F012C", 0x1F), 300.0, "tempo partida");
        close(ObdParser.pidValue("4121000A", 0x21), 10.0, "distancia MIL");
        close(ObdParser.pidValue("412F80", 0x2F), 50.196, "combustivel");
        java.util.Map<Integer, Double> csvValues =
                new java.util.HashMap<>();
        csvValues.put(0x0C, 800.0);
        java.util.List<DataSnapshot> csvSamples = java.util.Arrays.asList(
                new DataSnapshot(123L, "sensores", csvValues, "14,1V"));
        java.util.Map<String, String> csvV42 = new java.util.HashMap<>();
        csvV42.put("2449", "450 mV");
        String sensorCsv = DataSnapshot.csv(csvSamples,
                java.util.Arrays.asList(csvV42));
        check(sensorCsv.startsWith("timestamp_ms,")
                && sensorCsv.contains("123,800.000")
                && sensorCsv.contains("\"450 mV\""),
                "csv sensores OBD2/V42");

        // Interpretacao local: sem dados nao chuta
        java.util.List<DiagnosticInterpreter.Alert> noDataAlerts =
                DiagnosticInterpreter.interpret(
                        java.util.Collections.<Integer, Double>emptyMap(),
                        null, null, null);
        check(noDataAlerts.size() == 1
                && noDataAlerts.get(0).title.equals("Sem dados"),
                "interpretacao sem dados");
        // Cenario do Sandero: temp baixa, P0302, P0500, ajuste alto
        java.util.Map<Integer, Double> values = new java.util.HashMap<>();
        values.put(0x0C, 780.0); values.put(0x05, 58.0);
        values.put(0x11, 4.0); values.put(0x0B, 38.0);
        values.put(0x06, 8.0); values.put(0x07, 14.0);
        values.put(0x0D, 0.0);
        java.util.List<DiagnosticInterpreter.Alert> alerts =
                DiagnosticInterpreter.interpret(values,
                        java.util.Arrays.asList("P0302", "P0500"),
                        java.util.Collections.<String>emptyList(), 14.1);
        check(hasAlert(alerts, "Cilindro 2"), "alerta cilindro 2");
        check(hasAlert(alerts, "Sensor de velocidade"), "alerta sensor velocidade");
        check(hasAlert(alerts, "Temperatura baixa"), "alerta temp baixa");
        check(hasAlert(alerts, "Ajuste desviado"), "alerta ajuste combustivel");
        for (DiagnosticInterpreter.Alert a : alerts) {
            check(!a.evidence.isEmpty() && !a.possibleCause.isEmpty()
                    && !a.nextTest.isEmpty(), "alerta completo: " + a.title);
        }
        // Tensao baixa com motor ligado
        java.util.Map<Integer, Double> lowV = new java.util.HashMap<>();
        lowV.put(0x0C, 800.0);
        check(hasAlert(DiagnosticInterpreter.interpret(lowV,
                java.util.Collections.<String>emptyList(),
                java.util.Collections.<String>emptyList(), 12.2),
                "Tensão baixa"), "alerta tensao baixa");

        // Relatorio texto + JSON
        ReportBuilder.Data data = new ReportBuilder.Data();
        data.appVersion = "0.8.0";
        data.adapterName = "OBDII";
        data.protocol = "ISO 14230-4 KWP (5 baud init)";
        data.connectorVoltage = "14.1V";
        data.connected = true;
        data.liveValues = values;
        data.confirmedDtcs = java.util.Arrays.asList("P0302", "P0500");
        data.pendingDtcs = java.util.Collections.emptyList();
        data.snapshots.add(new DataSnapshot(1000L, "teste", values, "14.1V"));
        data.recordingSamples.add(new DataSnapshot(2000L, "gravacao", values, "14.1V"));
        data.recordingSamples.add(new DataSnapshot(3000L, "gravacao", values, "14.1V"));
        data.testHistory.add("Bico 1: Teste concluído.");
        data.rawLog = "> 010C\n< 410C0C30";
        String report = ReportBuilder.buildText(data);
        check(report.contains("SANDERO ATUADORES"), "relatorio titulo");
        check(report.contains("Sandero 2009/10 D4D V42"), "relatorio carro");
        check(report.contains("P0302"), "relatorio dtc");
        check(report.contains("Cilindro 2: Falha confirmada"), "relatorio cilindro");
        check(report.contains("Teste concluído"), "relatorio teste");
        check(report.contains("GRAVAÇÃO"), "relatorio gravacao");
        check(report.contains("410C0C30"), "relatorio registro bruto");
        String json = ReportBuilder.buildJson(data);
        check(json.contains("\"falhasConfirmadas\""), "json falhas");
        check(json.contains("P0500"), "json dtc");
        check(json.contains("\"interpretacaoLocal\""), "json interpretacao");
        check(ReportBuilder.escape("a\"b\nc").equals("a\\\"b\\nc"),
                "json escape");

        // Catalogo de sensores: detonacao sem PID, resto com PID
        check(SensorCatalog.ALL.length >= 14, "catalogo sensores");
        boolean knockNoPid = true;
        for (SensorCatalog.Sensor sensor : SensorCatalog.ALL) {
            check(!sensor.observe.isEmpty() && !sensor.symptom.isEmpty(),
                    "sensor completo: " + sensor.name);
            if (sensor.name.equals("Detonação")) knockNoPid = sensor.pid < 0;
        }
        check(knockNoPid, "detonacao sem numero inventado");
        // Snapshot imutavel e tensao
        DataSnapshot snap = new DataSnapshot(0L, "x", values, "12,4 V");
        values.put(0x0C, 1.0);
        check(snap.get(0x0C) == 780.0, "snapshot copia valores");
        close(DataSnapshot.parseVoltage("12,4 V"), 12.4, "parse tensao");

        // Regressao 0.3.1: botao de escolher conector sempre abre algo visivel
        check(BluetoothChoiceState.decide(true, true, true, 2)
                == BluetoothChoiceState.Action.SHOW_LIST, "lista com pareados");
        check(BluetoothChoiceState.decide(true, true, false, 1)
                == BluetoothChoiceState.Action.SHOW_LIST,
                "lista mesmo com bluetooth desligado se ha pareado");
        check(BluetoothChoiceState.decide(true, false, true, 2)
                == BluetoothChoiceState.Action.REQUEST_PERMISSION,
                "sem permissao pede permissao");
        check(BluetoothChoiceState.decide(true, true, false, 0)
                == BluetoothChoiceState.Action.ENABLE_BLUETOOTH,
                "sem pareado e desligado orienta ligar");
        check(BluetoothChoiceState.decide(true, true, true, 0)
                == BluetoothChoiceState.Action.PAIR_FIRST,
                "sem pareado orienta parear");
        check(BluetoothChoiceState.decide(false, true, true, 0)
                == BluetoothChoiceState.Action.NO_HARDWARE, "sem bluetooth");


        // Auditoria 0.4.0: lista fechada de comandos, somente leitura
        String[] allowed = {"ATZ","ATE0","ATL0","ATS0","ATH0","ATAT1",
                "ATSP0","ATI","ATRV","ATDP","ATDPN","0100","0104","0105",
                "0106","0107","010B","010C","010D","010E","010F","0111",
                "0114","0115","011F","0121","012F","0133","0142","0145","0149","014A","014C","03","07"};
        for (String cmd : allowed) {
            check(CommandPolicy.isAllowed(cmd), "permitido " + cmd);
            check(CommandPolicy.requireAllowed(" " + cmd.toLowerCase() + " ")
                    .equals(cmd), "normaliza " + cmd);
        }
        String[] denied = {"04","06","0600","08","09","0902","02","0A",
                "22F190","2E1234","2F1234","31010203","3E00","1003",
                "2701","ATSP1","ATSP6","ATSH7E0","ATCRA7E8","ATCAF0",
                "ATSTFF","0101","01FF","0110","AC005","AC015","AC027",
                "AC038","","AT","010","010C00",null};
        for (String cmd : denied) {
            check(!CommandPolicy.isAllowed(cmd), "bloqueado " + cmd);
            boolean refused = false;
            try { CommandPolicy.requireAllowed(cmd); }
            catch (SecurityException e) { refused = true; }
            check(refused, "recusa antes de enviar " + cmd);
        }
        for (SensorCatalog.Sensor sensor : SensorCatalog.ALL) {
            if (sensor.pid >= 0) {
                check(CommandPolicy.livePids().contains(sensor.pid),
                        "PID do catalogo permitido: " + sensor.name);
            }
        }
        check(CommandPolicy.adapterCommands().size() == 11,
                "somente 11 comandos AT do adaptador");
        check(CommandPolicy.livePids().size() == 21,
                "somente 21 PIDs de leitura ao vivo");


        // ---- Definicao DDT importada: exemplo nunca executa ----
        try {
            String example = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get("examples/EXEMPLO_FICTICIO_V42.xml")),
                    "UTF-8");
            DdtDefinition ex = DdtDefinition.parseBytes(
                    example.getBytes("UTF-8"), "EXEMPLO_FICTICIO_V42.xml");
            check(ex.exampleOnly, "exemplo marcado como ficticio");
            check(ex.plans.containsKey(DdtDefinition.RealTest.INJECTOR_1),
                    "exemplo mapeia bico 1");
            check(!ex.plans.get(DdtDefinition.RealTest.INJECTOR_1).executable(),
                    "exemplo nao habilita teste real");
            check(ex.executableCount() == 0, "exemplo zero executaveis");

            // Definicao completa (bytes de teste do parser, nao do carro)
            String full = "<DDT><Target Name=\"Valeo V42 D4D Sandero\" "
                    + "Protocol=\"CAN\" Baudrate=\"500000\" "
                    + "CANSendAddress=\"7E0\" CANReceiveAddress=\"7E8\">"
                    + "<AutoIdent DiagVersion=\"06\"/>"
                    + "<Requests>"
                    + "<Request Name=\"AC006 Cylinder 2 injector\"><ManuelSend/>"
                    + "<Sent><SentBytes>310601</SentBytes></Sent>"
                    + "<Received MinBytes=\"3\"><ReplyBytes>710601</ReplyBytes>"
                    + "</Received></Request>"
                    + "<Request Name=\"AC039 High speed fan\"><ManuelSend/>"
                    + "<Sent><SentBytes>313901</SentBytes></Sent>"
                    + "<Received MinBytes=\"3\"><ReplyBytes>713901</ReplyBytes>"
                    + "</Received></Request>"
                    + "</Requests></Target></DDT>";
            DdtDefinition def = DdtDefinition.parseBytes(
                    full.getBytes("UTF-8"), "V42_D4D.xml");
            check(def.v42Compatible, "V42 Vdiag 06 compativel");
            check(!def.plans.get(DdtDefinition.RealTest.INJECTOR_2).executable()
                    && def.plans.get(DdtDefinition.RealTest.INJECTOR_2)
                            .describe().contains("identificação 6180 ausente"),
                    "XML sem 6180 nao libera bico 2");
            check(!def.plans.get(DdtDefinition.RealTest.FAN_HIGH).executable(),
                    "XML sem 6180 nao libera ventoinha alta");

            // Sem enderecamento CAN: bloqueia, nao chuta
            String noAddr = full.replace(" CANSendAddress=\"7E0\"", "")
                    .replace(" CANReceiveAddress=\"7E8\"", "");
            DdtDefinition blocked = DdtDefinition.parseBytes(
                    noAddr.getBytes("UTF-8"), "V42_D4D.xml");
            check(!blocked.plans.get(DdtDefinition.RealTest.INJECTOR_2)
                    .executable(), "sem IDs CAN bloqueia");

            // ZIP contendo XML
            java.io.ByteArrayOutputStream zipOut =
                    new java.io.ByteArrayOutputStream();
            java.util.zip.ZipOutputStream zip =
                    new java.util.zip.ZipOutputStream(zipOut);
            zip.putNextEntry(new java.util.zip.ZipEntry("ecu/V42_D4D.xml"));
            zip.write(full.getBytes("UTF-8"));
            zip.closeEntry();
            zip.close();
            DdtDefinition fromZip = DdtDefinition.parseBytes(
                    zipOut.toByteArray(), "ecu.zip");
            check(fromZip.executableCount() == 0,
                    "ZIP XML importa mas nao executa sem 6180");

            // XXE recusado
            boolean xxeBlocked = false;
            try {
                DdtDefinition.parseBytes(("<?xml version=\"1.0\"?>"
                        + "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                        + "<DDT>&e;</DDT>").getBytes("UTF-8"), "x.xml");
            } catch (Exception e) { xxeBlocked = true; }
            check(xxeBlocked, "XXE/DOCTYPE recusado");
        } catch (Exception e) {
            throw new AssertionError("testes DDT falharam: " + e, e);
        }


        // ---- JSON DDT4All: fixture sintetica minima equivalente ----
        // Estrutura/rotulos minimos para o parser; NAO e a definicao
        // real de nenhum carro e nao foi copiada de base alguma.
        try {
            String jdef = syntheticV42Json();
            DdtDefinition jd = DdtDefinition.parseBytes(
                    jdef.getBytes("UTF-8"), "V42_sintetico.json");
            check(jd.v42Compatible, "JSON sintetico V42 compativel: "
                    + jd.compatibilityNote);
            check(jd.executableCount() == 13,
                    "JSON libera 13 testes: " + jd.executableCount());
            check("7E0".equals(jd.canSendId) && "7E8".equals(jd.canReceiveId),
                    "JSON CAN 7E0/7E8");
            DdtDefinition.TestPlan inj1 = jd.plans.get(
                    DdtDefinition.RealTest.INJECTOR_1);
            check(inj1.isOutputControl() && inj1.outputControlId == 53,
                    "bico 1 id 53");
            check("303500".equals(inj1.steps.get(0).request.sentBytes),
                    "start bico 1 = 30 35 00");
            check("303501".equals(inj1.steps.get(1).request.sentBytes),
                    "status bico 1 = 30 35 01");
            check("303511".equals(inj1.stopRequests.get(0).sentBytes),
                    "stop bico 1 = 30 35 11");
            check("10C0".equals(inj1.sessionRequest.sentBytes),
                    "sessao estendida 10C0");
            check("1081".equals(inj1.defaultSessionRequest.sentBytes),
                    "sessao padrao 1081");
            check("3E01".equals(inj1.testerPresentRequest.sentBytes),
                    "tester present 3E01");
            check(jd.plans.get(DdtDefinition.RealTest.THROTTLE)
                    .outputControlId == 1, "borboleta id 1");
            check(jd.plans.get(DdtDefinition.RealTest.FUEL_PUMP)
                    .outputControlId == 2, "bomba id 2");
            check(jd.plans.get(DdtDefinition.RealTest.FAN_LOW)
                    .outputControlId == 3, "ventoinha baixa id 3");
            check(jd.plans.get(DdtDefinition.RealTest.FAN_HIGH)
                    .outputControlId == 4, "ventoinha alta id 4");
            check(jd.plans.get(DdtDefinition.RealTest.CANISTER)
                    .outputControlId == 32, "canister id 32");
            check(jd.plans.get(DdtDefinition.RealTest.INJECTOR_4)
                    .outputControlId == 56, "bico 4 id 56");
            check(inj1.describe().contains("Duração: 3 s")
                    && inj1.describe().contains("Identificação da central"),
                    "descricao curta do teste");

            // ZIP com JSON + .json.layout (layout ignorado)
            java.io.ByteArrayOutputStream zipOut2 =
                    new java.io.ByteArrayOutputStream();
            java.util.zip.ZipOutputStream zip2 =
                    new java.util.zip.ZipOutputStream(zipOut2);
            zip2.putNextEntry(new java.util.zip.ZipEntry("V42_sintetico.json"));
            zip2.write(jdef.getBytes("UTF-8"));
            zip2.closeEntry();
            zip2.putNextEntry(new java.util.zip.ZipEntry(
                    "V42_sintetico.json.layout"));
            zip2.write("{}".getBytes("UTF-8"));
            zip2.closeEntry();
            zip2.close();
            DdtDefinition fromZipJson = DdtDefinition.parseBytes(
                    zipOut2.toByteArray(), "definicao.zip");
            check(fromZipJson.executableCount() == 13,
                    "ZIP com JSON importa e ignora .layout");

            // Desvios da estrutura bloqueiam, nao adaptam no chute
            check(DdtDefinition.parseBytes(jdef.replace(
                    "\"send_id\":\"7E0\"", "\"send_id\":\"7E1\"")
                    .getBytes("UTF-8"), "x.json").executableCount() == 0,
                    "send_id diferente bloqueia");
            check(DdtDefinition.parseBytes(jdef.replace(
                    "\"Fuel injector 1\"", "\"Fuel injector X\"")
                    .getBytes("UTF-8"), "x.json").executableCount() == 0,
                    "rotulo de atuador diferente bloqueia");
            check(DdtDefinition.parseBytes(jdef.replace(
                    "\"sentbytes\":\"10C0\"", "\"sentbytes\":\"10C1\"")
                    .getBytes("UTF-8"), "x.json").executableCount() == 0,
                    "sessao diferente bloqueia");
            check(DdtDefinition.parseBytes(jdef.replace(
                    "\"diagversion\":\"6\"", "\"diagversion\":\"9\"")
                    .getBytes("UTF-8"), "x.json").executableCount() == 0,
                    "sem Vdiag 06 bloqueia");

            // Status/resposta negativa do Output Control
            check(DdtDefinition.parseOutputControlStatus(
                    "7E8 03 70 35 01", 53) == 1, "status running com header");
            check(DdtDefinition.parseOutputControlStatus(
                    "703511", 53) == 17, "status manually stopped");
            check(DdtDefinition.parseOutputControlStatus(
                    "7E803703520", 53) == 32, "status conditions");
            check(DdtDefinition.parseOutputControlStatus(
                    "NO DATA", 53) == -1, "sem status = -1");
            check(DdtDefinition.isNegativeResponse("7E8 03 7F 30 22", "30"),
                    "negativa 7F30");
            check(!DdtDefinition.isNegativeResponse("703501", "30"),
                    "positiva nao e negativa");

            // JSON malformado e recusado
            boolean badJson = false;
            try { MiniJson.parse("{\"a\":1} lixo"); }
            catch (Exception e) { badJson = true; }
            check(badJson, "JSON com lixo apos documento recusado");
            boolean badJson2 = false;
            try { MiniJson.parse("{\"a\":}"); }
            catch (Exception e) { badJson2 = true; }
            check(badJson2, "JSON malformado recusado");


            // Identificacao da ECU real: match/mismatch/sem leitura.
            // Resposta sintetica 6180 (26 bytes): diag no byte 8,
            // supplier ASCII bytes 9-11, software 17-18, versao 19-20.
            check("2180".equals(inj1.identificationRequest.sentBytes),
                    "identificacao 2180 no plano");
            String identOk = "6180" + "3132333435" + "06"
                    + "504956" + "3637383930" + "002A" + "0099"
                    + "0000" + "01" + "01" + "01" + "00";
            DdtDefinition.EcuIdentification idOk =
                    DdtDefinition.parseIdentification(identOk);
            check(idOk != null && idOk.diagVersion == 6
                    && "PIV".equals(idOk.supplier)
                    && "002A".equals(idOk.software)
                    && "0099".equals(idOk.version),
                    "ident decodificada: "
                            + (idOk == null ? "null" : idOk.describe()));
            check(jd.identificationMatches(idOk),
                    "ident compativel libera (match)");
            // Mesmo conteudo em quadros CAN 7E8 com PCI ISO-TP
            String identFrames = "7E8 10 1A 61 80 31 32 33 34\n"
                    + "7E8 21 35 06 50 49 56 36 37\n"
                    + "7E8 22 38 39 30 00 2A 00 99\n"
                    + "7E8 23 00 00 01 01 01 00";
            DdtDefinition.EcuIdentification idFrames =
                    DdtDefinition.parseIdentification(identFrames);
            check(idFrames != null && jd.identificationMatches(idFrames),
                    "ident em quadros CAN decodifica e bate");
            // Mismatches bloqueiam
            check(!jd.identificationMatches(
                    DdtDefinition.parseIdentification(
                            identOk.replace("3506504956", "3505504956"))),
                    "Vdiag 05 nao libera atuador");
            check(!jd.identificationMatches(
                    DdtDefinition.parseIdentification(
                            identOk.replace("504956", "414243"))),
                    "fornecedor diferente nao libera");
            check(!jd.identificationMatches(
                    DdtDefinition.parseIdentification(
                            identOk.replace("002A0099", "002B0099"))),
                    "software diferente nao libera");
            check(!jd.identificationMatches(
                    DdtDefinition.parseIdentification(
                            identOk.replace("002A0099", "002A0088"))),
                    "versao fora do AutoIdent nao libera");
            // Sem leitura confiavel bloqueia
            check(DdtDefinition.parseIdentification("NO DATA") == null,
                    "NO DATA sem ident");
            check(DdtDefinition.parseIdentification("7E8 03 7F 21 22")
                    == null, "negativa 7F21 sem ident");
            check(DdtDefinition.parseIdentification("6180") == null,
                    "resposta curta sem ident");
            check(!jd.identificationMatches(null),
                    "sem ident nao libera atuador");
            // Definicao sem pedido de identificacao nao executa
            check(DdtDefinition.parseBytes(jdef.replace(
                    "DataRead.Identification.RenaultR2",
                    "DataRead.OutraCoisa")
                    .getBytes("UTF-8"), "x.json").executableCount() == 0,
                    "sem pedido de identificacao bloqueia");

            // Somente leitura fora do plano: Output Control solto nao
            // passa pela lista fechada de comandos.
            check(!CommandPolicy.isAllowed("303500"),
                    "output control solto bloqueado");
            check(!CommandPolicy.isAllowed("10C0"),
                    "sessao solta bloqueada");
            check(!CommandPolicy.isAllowed("ATSP6"),
                    "protocolo forcado solto bloqueado");
            check(!CommandPolicy.isAllowed("ATSH7E0"),
                    "cabecalho solto bloqueado");
        } catch (Exception e) {
            throw new AssertionError("testes JSON DDT falharam: " + e, e);
        }


        // ---- 0.7.0: pronto sem importar arquivo ----
        DdtDefinition builtIn = DdtDefinition.builtInSandero2009V42();
        check(builtIn.builtIn, "plano embutido marcado");
        check(builtIn.executableCount() == 13,
                "13 testes reais prontos sem importacao");
        check("V42_2A".equals(builtIn.targetName)
                && "7E0".equals(builtIn.canSendId)
                && "7E8".equals(builtIn.canReceiveId)
                && "7A".equals(builtIn.functionalAddress),
                "embutido V42_2A CAN 7E0/7E8 funcional 7A");
        int[] expectedIds = {1, 2, 3, 4, 32, 53, 54, 55, 56, 39, 68, 69, 70};
        DdtDefinition.RealTest[] expectedTests = {
                DdtDefinition.RealTest.THROTTLE,
                DdtDefinition.RealTest.FUEL_PUMP,
                DdtDefinition.RealTest.FAN_LOW,
                DdtDefinition.RealTest.FAN_HIGH,
                DdtDefinition.RealTest.CANISTER,
                DdtDefinition.RealTest.INJECTOR_1,
                DdtDefinition.RealTest.INJECTOR_2,
                DdtDefinition.RealTest.INJECTOR_3,
                DdtDefinition.RealTest.INJECTOR_4,
                DdtDefinition.RealTest.AC_RELAY,
                DdtDefinition.RealTest.PTC_1,
                DdtDefinition.RealTest.PTC_2,
                DdtDefinition.RealTest.PTC_3};
        for (int i = 0; i < expectedTests.length; i++) {
            DdtDefinition.TestPlan plan = builtIn.plans.get(expectedTests[i]);
            String idHex = String.format(java.util.Locale.US, "%02X",
                    expectedIds[i]);
            check(plan != null && plan.executable()
                    && plan.outputControlId == expectedIds[i],
                    "embutido executavel " + expectedTests[i]);
            check(("30" + idHex + "00").equals(
                    plan.steps.get(0).request.sentBytes),
                    "start embutido " + expectedTests[i]);
            check(("30" + idHex + "01").equals(
                    plan.steps.get(1).request.sentBytes),
                    "status embutido " + expectedTests[i]);
            check(("30" + idHex + "11").equals(
                    plan.stopRequests.get(0).sentBytes),
                    "stop embutido " + expectedTests[i]);
            check("2180".equals(plan.identificationRequest.sentBytes)
                    && "10C0".equals(plan.sessionRequest.sentBytes)
                    && "1081".equals(plan.defaultSessionRequest.sentBytes)
                    && "3E01".equals(plan.testerPresentRequest.sentBytes),
                    "trava/sessoes embutidas " + expectedTests[i]);
        }
        check(DdtDefinition.OUTPUT_CONTROL_OBSERVE_MS == 3000L,
                "janela embutida de 3 segundos");
        check(builtIn.summary().contains("Testes disponíveis: 13")
                && !builtIn.summary().contains("SHA-256"),
                "resumo embutido sem exigir arquivo");
        String[] acceptedVersions = {"0042", "0044", "0050", "0056"};
        for (String diag : new String[]{"04", "06"}) {
            for (String version : acceptedVersions) {
                String ident = "6180" + "3132333435" + diag
                        + "504956" + "3637383930" + "002A" + version
                        + "0000" + "01" + "01" + "01" + "00";
                check(builtIn.identificationMatches(
                        DdtDefinition.parseIdentification(ident)),
                        "ident embutida aceita Vdiag " + diag
                                + " versao " + version);
            }
        }
        check(!builtIn.identificationMatches(
                DdtDefinition.parseIdentification(
                        "6180" + "3132333435" + "05" + "504956"
                                + "3637383930" + "002A0056"
                                + "0000" + "01" + "01" + "01" + "00")),
                "ident embutida recusa Vdiag 05");
        check(!builtIn.identificationMatches(
                DdtDefinition.parseIdentification(
                        "6180" + "3132333435" + "06" + "504956"
                                + "3637383930" + "002A0099"
                                + "0000" + "01" + "01" + "01" + "00")),
                "ident embutida recusa versao nao aceita");
        check(!builtIn.identificationMatches(null),
                "ident embutida ausente bloqueia");
        check(DdtDefinition.outputControlStatusText(1).equals("Em execução")
                && DdtDefinition.outputControlStatusText(2).equals("Parado")
                && DdtDefinition.outputControlStatusText(17)
                        .equals("Parado")
                && DdtDefinition.outputControlStatusText(18)
                        .equals("Parada anormal")
                && DdtDefinition.outputControlStatusText(32)
                        .equals("Condições não atendidas")
                && DdtDefinition.outputControlStatusText(34)
                        .equals("Pedido inválido"),
                "significados de status embutidos");

        // ---- Sensores proprietários V42 ----
        check(V42SensorCatalog.ALL.length >= 45,
                "catalogo V42 amplo");
        java.util.Map<String, V42SensorCatalog.Sensor> v42 =
                new java.util.HashMap<>();
        for (V42SensorCatalog.Sensor sensor : V42SensorCatalog.ALL) {
            v42.put(sensor.did + ":" + sensor.name, sensor);
            check(!sensor.name.toUpperCase(java.util.Locale.US)
                    .contains("ABS")
                    && !sensor.name.toLowerCase(java.util.Locale.US)
                    .contains("airbag"), "sem modulo removido: "
                    + sensor.name);
        }
        check("750 mV".equals(V42SensorCatalog.decode(
                v42.get("200B:Pedal trilha 1"), "7E8 05 62 20 0B 02 EE")),
                "pedal trilha mV");
        check("25,0 %".equals(V42SensorCatalog.decode(
                v42.get("2415:Borboleta trilha 1"), "62241501F4")),
                "borboleta trilha %");
        check("90,0 °C".equals(V42SensorCatalog.decode(
                v42.get("2001:Temperatura do motor"), "6220010E2E")),
                "temperatura V42");
        check("Baixa + alta".equals(V42SensorCatalog.decode(
                v42.get("204A:Pedido de ventoinha"), "62204AF0")),
                "pedido ventoinha bits");
        check("Pressionado confirmado".equals(V42SensorCatalog.decode(
                v42.get("200F:Pedal de freio"), "62200F20")),
                "freio consolidado");
        check("Pressionado".equals(V42SensorCatalog.decode(
                v42.get("2059:Pedal de embreagem"), "62205980")),
                "embreagem bit");
        check("Malha fechada".equals(V42SensorCatalog.decode(
                v42.get("284E:Regulação de riqueza"), "62284E10")),
                "riqueza estado");
        check("4000 µs".equals(V42SensorCatalog.decode(
                v42.get("2854:Tempo de injeção 1"), "62285401F400")),
                "injecao 17 bits");
        check(V42SensorCatalog.decode(
                v42.get("2847:Detonação cilindro 1"), "7F2231") == null,
                "negativa V42 sem valor");
        check(V42SensorCatalog.decode(
                v42.get("2847:Detonação cilindro 1"), "NO DATA") == null,
                "sem dados V42 sem valor");

        // UCH B90: identificacao, atuadores e configuracoes reversiveis.
        String uchIdent = "6180" + "0000000000" + "08"
                + "303031" + "0000000000" + "0522" + "0500" + "000000000000";
        UchCatalog.Identification uch =
                UchCatalog.parseIdentification(uchIdent);
        check(uch != null && uch.matches() && uch.diagVersion == 8,
                "UCH Vdiag 08 aceita");
        check(!UchCatalog.parseIdentification(
                uchIdent.replace("08" + "303031", "04" + "303031")).matches(),
                "UCH Vdiag 04 bloqueada");
        check(UchCatalog.Actuator.LOCK.startRequest().equals("30800001")
                && UchCatalog.Actuator.LOCK.stopRequest().equals("30800000"),
                "UCH trava request");
        check(UchCatalog.actuatorStatus("708001", UchCatalog.Actuator.LOCK) == 1,
                "UCH status atuador");
        byte[] uchConfig = UchCatalog.parseConfig("61D0FF000000");
        check(UchCatalog.configValue(uchConfig,
                UchCatalog.Config.OVERSPEED_BUZZER), "UCH config bit");
        check(UchCatalog.Config.CAR_PERMISSION.onRequest.equals("3BD0030201")
                && UchCatalog.Config.AUTO_LOCK.onRequest.equals("3BD0040201")
                && UchCatalog.Config.AUTO_LOCK.offRequest.equals("3BD0040200"),
                "UCH CAR permissao/cliente separados");
        check(UchCatalog.Config.LOCK_BUTTON_ONE_POSITION.label(true)
                        .equals("1 posição")
                && UchCatalog.Config.KEY_TWO_BUTTONS.label(false)
                        .equals("1 botão"),
                "UCH rotulos configuracao");
        byte[] uchFactory = UchCatalog.bytesAfter(
                "61D1" + "0000000000" + "26" + "0000" + "08" + "000000000000000000000000000000000000000000000000000000000000",
                "61D1");
        check(UchCatalog.parameterRaw(uchFactory,
                        UchCatalog.Parameter.INTERIOR_TIMER) == 0x26
                && UchCatalog.Parameter.INTERIOR_TIMER.formatRaw(0x26)
                        .equals("30.4 s")
                && UchCatalog.Parameter.AUTO_LOCK_SPEED.request(8)
                        .equals("3BD12708"),
                "UCH parametro escala/request");
        check(!UchCatalog.Parameter.WIPER_RESUME.writable
                && !UchCatalog.Parameter.DOUBLE_PRESS_TIME.writable,
                "UCH parametros incertos somente leitura");
        check(Boolean.TRUE.equals(UchCatalog.stateValue(
                        "61DC0000080000", UchCatalog.State.FRONT_DOORS))
                && Boolean.TRUE.equals(UchCatalog.faultValue(
                        "6194200000000000000000", UchCatalog.Fault.FRONT_WIPER_PARK)),
                "UCH estados/falhas bits");
        check("12.34 km/h".equals(UchCatalog.speedValue(
                        "61DE0004D2000000000000000000"))
                && UchCatalog.batteryVoltageValue(
                        "61DE000000000000000000000000B2") != null,
                "UCH valores codificados");
        check(UchCatalog.Actuator.values().length == 14
                && UchCatalog.Config.values().length == 16
                && UchCatalog.Parameter.values().length == 27
                && UchCatalog.State.values().length == 40
                && UchCatalog.Fault.values().length == 12,
                "UCH catalogo completo seguro");
        check(UchStandardReview.comparableCount() == 43
                && UchStandardReview.adjustableCount() == 38
                && UchStandardReview.nonAdjustableCount() == 5,
                "UCH padrao contagens");
        check(!UchStandardReview.factoryValue(
                        UchCatalog.Config.CAR_PERMISSION)
                && UchStandardReview.factoryValue(
                        UchCatalog.Config.AUTO_LOCK)
                && UchStandardReview.factoryValue(
                        UchCatalog.Config.REAR_WIPER)
                && !UchStandardReview.factoryValue(
                        UchCatalog.Config.REAR_DEFOG),
                "UCH padrao configuracoes definicao");
        check(UchStandardReview.factoryRaw(
                        UchCatalog.Parameter.INTERIOR_TIMER) == 38
                && UchStandardReview.factoryRaw(
                        UchCatalog.Parameter.AUTO_LOCK_SPEED) == 8
                && UchStandardReview.factoryRaw(
                        UchCatalog.Parameter.INDICATOR_PERIOD) == 8,
                "UCH padrao parametros definicao");
        check(!UchStandardReview.adjustable(
                        UchCatalog.Config.LOCK_BUTTON_ONE_POSITION)
                && !UchStandardReview.adjustable(
                        UchCatalog.Config.RF_PRESENT)
                && !UchStandardReview.adjustable(
                        UchCatalog.Config.KEY_TWO_BUTTONS),
                "UCH padrao exclui chave/botao");
        java.util.Map<String, Boolean> standardConfigs =
                new java.util.HashMap<>();
        java.util.Map<String, Integer> standardParameters =
                new java.util.HashMap<>();
        for (UchCatalog.Config config : UchCatalog.Config.values()) {
            standardConfigs.put(config.name(),
                    UchStandardReview.factoryValue(config));
        }
        for (UchCatalog.Parameter parameter
                : UchCatalog.Parameter.values()) {
            standardParameters.put(parameter.name(),
                    UchStandardReview.factoryRaw(parameter));
        }
        check(UchStandardReview.differences(
                standardConfigs, standardParameters).isEmpty(),
                "UCH padrao sem diferencas");
        standardConfigs.put(UchCatalog.Config.AUTO_LOCK.name(), false);
        standardConfigs.put(UchCatalog.Config.RF_PRESENT.name(), false);
        standardParameters.put(
                UchCatalog.Parameter.AUTO_LOCK_SPEED.name(), 12);
        standardParameters.put(
                UchCatalog.Parameter.WIPER_RESUME.name(), 9);
        java.util.List<UchStandardReview.Item> standardDiffs =
                UchStandardReview.differences(
                        standardConfigs, standardParameters);
        check(standardDiffs.size() == 4
                && standardDiffs.get(0).adjustable
                && !standardDiffs.get(1).adjustable
                && !standardDiffs.get(2).adjustable
                && standardDiffs.get(3).adjustable
                && standardDiffs.get(3).describe()
                        .contains("atual 12 km/h • padrão 8 km/h"),
                "UCH padrao diferencas ajustaveis");
        java.util.List<MileageLog.Record> mileage =
                MileageLog.parseImport(
                        "2026-12-24;12,5;teste\n7.5;manual",
                        "2026-12-24", 100);
        check(mileage.size() == 2
                && Math.abs(MileageLog.total(100000, mileage)
                        - 100020.0) < 0.001
                && MileageLog.decode(MileageLog.encode(mileage)).size() == 2
                && MileageLog.csv(100000, mileage)
                        .contains("100012.5"),
                "quilometragem manual/importacao/csv");
        // Regressao 1.2.1: selecao pelo cartao inteiro (motor e UCH).
        String mainActivity;
        try {
            mainActivity = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get(
                            "app/src/main/java/br/com/antonio/"
                                    + "sanderoatuadores/MainActivity.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError("FALHOU: ler MainActivity", e);
        }
        check(!mainActivity.contains("buildActuatorSideColumn()")
                && !mainActivity.contains("actuatorSideColumn")
                && mainActivity.contains(
                        "section.addView(actuatorSelectorCard(\"Ventoinha\"")
                && mainActivity.contains(
                        "section.addView(actuatorSelectorCard(\"Bicos injetores\"")
                && mainActivity.contains(
                        "section.addView(actuatorSelectorCard(\"Aquecedor PTC\"")
                && mainActivity.contains("dp(compact ? 230 : 300)")
                && !mainActivity.contains("modelStatusView"),
                "sem coluna lateral, cartoes abaixo, PTC visivel, modelo limpo");
        check(!mainActivity.contains("headerKmView")
                && !mainActivity.contains("refreshHeaderKm")
                && mainActivity.contains("mileageTab = ghostButton(\"Km\"")
                && mainActivity.contains("MileageLog.total("),
                "sem Km no topo, aba Km manual mantida");
        check(mainActivity.contains(
                        "item.setOnClickListener(v -> selectUchActuator(actuator))"),
                "cartao UCH inteiro seleciona");
        check(mainActivity.contains("\"Selecionado: \" + test.title")
                && mainActivity.contains(
                        "\"Selecionado: \" + actuator.title"),
                "status Selecionado motor/UCH");
        check(mainActivity.contains("refreshActuatorSelection()")
                && mainActivity.contains("refreshUchActuatorSelection()")
                && mainActivity.contains("● SELECIONADO"),
                "destaque visual do selecionado");
        check(mainActivity.contains("selectTest(test);")
                && mainActivity.contains("confirmTest(test);")
                && mainActivity.contains(
                        "selectUchActuator(actuator);\n            confirmUchActuator(actuator);"),
                "Testar confirma o item selecionado");
        // Regressao: seletores nos cartoes abaixo, cilindros e TESTANDO.
        check(mainActivity.contains("actuatorSelectorCard(\"Bicos injetores\"")
                && mainActivity.contains(
                        "addToListMap(actuatorQuickButtons, test, button)")
                && mainActivity.contains(
                        "addToListMap(cylinderQuickButtons, cylinder, button)"),
                "seletores atuadores/cilindros nos cartoes");
        check(mainActivity.contains("Sem coluna lateral: cartoes agrupados abaixo")
                && mainActivity.contains("actuatorDetailCard(")
                && mainActivity.contains("DdtDefinition.RealTest.THROTTLE")
                && mainActivity.contains("DdtDefinition.RealTest.AC_RELAY"),
                "atuadores sem duplicidade: so cartoes abaixo");
        check(mainActivity.contains("for (DdtDefinition.RealTest test : actuatorTests())")
                && mainActivity.contains("confirmTest(cylinderTest(number), number)"),
                "13 atuadores e cilindros 1-4");
        check(mainActivity.contains("\"● TESTANDO\"")
                && mainActivity.contains("pulseRunnable")
                && mainActivity.contains("resultConfirmed = true")
                && mainActivity.contains("resultConfirmed = false"),
                "destaque pulsante e resultado");
        check(mainActivity.contains("cylinderSnapshot(cylinder, \"Antes\", true)")
                && mainActivity.contains("cylinderSnapshot(cylinder, \"Depois\", false)")
                && mainActivity.contains("\"010C\""),
                "cilindro RPM/falhas antes/depois");
        check(V42SensorCatalog.misfireCounter(1).did.equals("2841")
                && V42SensorCatalog.misfireCounter(4).did.equals("2844")
                && V42SensorCatalog.misfireTotal().did.equals("2874"),
                "contadores falha cilindro V42");
        check(SensorCatalog.ALL.length == 21
                && V42SensorCatalog.ALL.length == 56
                && mainActivity.contains("buildSensorsSection()")
                && mainActivity.contains("refreshSensorSelection()")
                && mainActivity.contains("\"Parar leitura\"")
                && mainActivity.contains("\"Retomar leitura\"")
                && !mainActivity.contains("primaryButton(\"Atualizar\"")
                && mainActivity.contains("liveWanted = true;")
                && mainActivity.contains("Lendo continuamente"),
                "sensores OBD2/V42 completos");
        // Auditoria de clicaveis: nenhum cartao/botao morto.
        check(DdtDefinition.RealTest.values().length == 13,
                "13 atuadores motor no inventario");
        check(!mainActivity.contains("setOnClickListener(null)"),
                "nenhum listener nulo");
        check(mainActivity.contains("item.setOnClickListener(listener)")
                && mainActivity.contains(
                        "labels.setOnClickListener(listener)"),
                "linha config/parametro UCH inteira clicavel");
        check(mainActivity.contains("somente leitura\")")
                && mainActivity.contains(
                        "item.setOnClickListener(v -> editMileageRecord(record))"),
                "estado/falha com retorno e historico Km clicavel");
        check(mainActivity.contains("box.setMinHeight(dp(52))")
                && mainActivity.contains("setOnCheckedChangeListener"),
                "checkbox checklist area de toque e estado");
        check(mainActivity.contains("toast(\"Aguardando operação\")")
                && mainActivity.contains("toast(\"Já conectado\")"),
                "toque ocupado/repetido com retorno");
        check(mainActivity.contains("showModule(0)")
                && mainActivity.contains("showModule(3)")
                && mainActivity.contains("showSection(0)")
                && mainActivity.contains("showSection(1)")
                && !mainActivity.contains("showSection(2)")
                && !mainActivity.contains(
                        "ghostButton(\"Gráficos\"")
                && mainActivity.contains(
                        "Dados ao vivo • leitura contínua automática")
                && mainActivity.contains("chooseChartSensor()")
                && mainActivity.contains("syncChartSelectionToCard()")
                && mainActivity.contains("refreshChart()")
                && mainActivity.contains("addSensorMiniChart(item, key, sensor.name)")
                && mainActivity.contains("refreshSensorMiniCharts()")
                && mainActivity.contains("sensorChartViews")
                && mainActivity.contains("Estado em texto • sem gráfico numérico"),
                "grafico principal e em todos os cartoes numericos");
        check(mainActivity.contains("\"Padrão da definição\"")
                && mainActivity.contains("\"Diferente do padrão: \"")
                && mainActivity.contains("\"Selecionar todos\"")
                && mainActivity.contains("\"Aplicar selecionados\"")
                && mainActivity.contains("\"Restaurar pré-ajuste\"")
                && mainActivity.contains("\"Não ajustável\""),
                "revisao padrao UCH na interface");
        check(mainActivity.contains(
                        "saveUchBackup(lastUchSnapshot, false,")
                && mainActivity.contains("\"uch_standard_backup\"")
                && mainActivity.contains("applyUchStandard(selected)"),
                "backup pre-ajuste obrigatorio");
        check(mainActivity.contains("\"Referência: \" + sensor.observe")
                && mainActivity.contains("\"Sem padrão definido\"")
                && mainActivity.contains("\"Borboleta • leitura\"")
                && mainActivity.contains("sem ajuste de adaptação")
                && mainActivity.contains(
                        "confirmTest(DdtDefinition.RealTest.THROTTLE)"),
                "sensores referencia ou sem padrao");

        // Regressao 1.4.1: transporte real V42/UCH dos prints do carro.
        check("ATSP6".equals(ElmTransport.canProtocolCommand(
                        "7E0", "10400"))
                && "ATSP6".equals(ElmTransport.canProtocolCommand(
                        "7E0", ""))
                && "ATSP6".equals(ElmTransport.canProtocolCommand(
                        "7E0", "0"))
                && "ATSP6".equals(ElmTransport.canProtocolCommand(
                        "7E0", "500000"))
                && "ATSP8".equals(ElmTransport.canProtocolCommand(
                        "7E0", "250000")),
                "baudrate DDT 10400 nao vira CAN incompativel");
        check(ElmTransport.isAdapterRefusal("?")
                && ElmTransport.isNoData("SEARCHING... OK NO DATA")
                && ElmTransport.isNoData("OK NO DATA")
                && !ElmTransport.isAdapterRefusal("OK"),
                "recusa adaptador diferente de sem resposta");
        String elmClient;
        try {
            elmClient = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get(
                            "app/src/main/java/br/com/antonio/"
                                    + "sanderoatuadores/Elm327Client.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError("FALHOU: ler Elm327Client", e);
        }
        check(elmClient.contains("adapterCommand(elmProtocol, true)")
                && elmClient.contains("adapterFormatting(headers)")
                && elmClient.contains("\"ATCRA\" + padId")
                && elmClient.contains("adapterCommand(\"ATCAF1\", false)")
                && elmClient.contains("adapterCommand(\"ATSTFF\", false)")
                && elmClient.contains("adapterCommand(\"ATAT0\", false)"),
                "sequencia CAN V42 antes de 2180");
        check(elmClient.contains("identifyV42(")
                && elmClient.contains("identifyExactKwp(")
                && elmClient.contains("identifyV42CanZip(")
                && elmClient.contains("finalKwpFailure(")
                && elmClient.contains("Abra Terminal / log."),
                "identificacao V42 exata K-line, CAN fallback");
        check(elmClient.contains("renaultKwpExactSetupCommands")
                && elmClient.contains("shortNoResponse("),
                "UCH usa sequencia exata ATIIA26");
        check(elmClient.contains("connectionDiagnostic()")
                && elmClient.contains("{\"ATI\", \"ATRV\", \"ATDP\", \"ATDPN\"}")
                && mainActivity.contains("\"Terminal / log\"")
                && mainActivity.contains("shareConnectionLog(logText)")
                && mainActivity.contains("ElmTransport.sanitizeLog"),
                "diagnostico conexao compartilhavel");

        // Regressao 1.4.2: diagnostico real ATDPN A5 + CAN ERROR.
        check(ElmTransport.protocolNumberValue("A5") == 5
                && ElmTransport.protocolNumberValue("5") == 5
                && ElmTransport.protocolNumberValue("A6") == 6
                && ElmTransport.isKwpFastProtocolNumber("A5")
                && !ElmTransport.isKwpFastProtocolNumber("6"),
                "ATDPN A5 e protocolo KWP rapido");
        check("827AF1".equals(ElmTransport.kwpHeader("7A"))
                && "686AF1".equals(ElmTransport.iso9141Header("6A"))
                && ElmTransport.kwpHeader("ZZ").isEmpty(),
                "cabecalhos KWP 827AF1 e ISO 686AF1");
        check(java.util.Arrays.equals(
                        ElmTransport.v42TransportOrder(""),
                        new String[]{"KWP_FAST_DYN", "CAN"})
                && java.util.Arrays.equals(
                        ElmTransport.v42TransportOrder("KWP_FAST_82", true),
                        new String[]{"KWP_FAST_DYN", "CAN"}),
                "ordem V42 exata K-line, CAN fallback");
        check(ElmTransport.isCanError("CAN ERROR")
                && ElmTransport.isBusInitOk("BUS INIT: OK")
                && !ElmTransport.isBusInitOk("?")
                && ElmTransport.isUsableResponse("4100BE1FA813", "4100")
                && !ElmTransport.isUsableResponse("NO DATA", "4100")
                && !ElmTransport.isUsableResponse("CAN ERROR", "4100"),
                "respostas CAN/K-line/OBD2 distinguidas");
        check(elmClient.contains("identifyExactKwp(")
                && elmClient.contains("827AF1")
                && elmClient.contains("Transporte V42 que respondeu")
                && elmClient.contains("Abra Terminal / log."),
                "V42 exata K-line guarda transporte validado");
        check(elmClient.contains("public String readObd(")
                && elmClient.contains("isKwpFastProtocolNumber")
                && elmClient.contains("\"ATSP3\"")
                && elmClient.contains("\"686AF1\"")
                && elmClient.contains("Transporte OBD2 que respondeu")
                && mainActivity.contains("startLive()")
                && mainActivity.contains("0x0C, 0x14, 0x15")
                && mainActivity.contains("elm.readObd(\"010C\"")
                && mainActivity.contains("elm.readObd(cmd"),
                "sensores OBD2 reutilizam K-line sem forcar CAN");

        // 3.1.22: sequencia exata motor 7A / UCH 26, sem variantes.
        // 10C0/2180 tem 2 bytes: ATSH82; wakeup 3E segue ATWM81.
        check(java.util.Arrays.equals(
                        ElmTransport.renaultKwpExactSetupCommands("7A"),
                        new String[]{"ATH1", "ATSH827AF1",
                                "ATWM817AF13E", "ATIB10", "ATSTFF",
                                "ATSP5", "ATIIA7A"})
                && java.util.Arrays.equals(
                        ElmTransport.renaultKwpExactSetupCommands("26"),
                        new String[]{"ATH1", "ATSH8226F1",
                                "ATWM8126F13E", "ATIB10", "ATSTFF",
                                "ATSP5", "ATIIA26"})
                && "827AF1".equals(
                        ElmTransport.renaultKwpExactHeader("7A"))
                && "8226F1".equals(
                        ElmTransport.renaultKwpExactHeader("26")),
                "configuracao exata antes do primeiro pedido");
        check(elmClient.contains("initializeExactKwp(")
                && elmClient.contains("sleepChecked(5000)")
                && elmClient.contains("espera ~5s apos ATPC")
                && elmClient.contains("827AF1")
                && elmClient.contains("8226F1")
                && !elmClient.contains("ATSH817AF1")
                && !elmClient.contains("ATSH8126F1"),
                "ATPC espera 5s antes de nova inicializacao");
        int exactStart = elmClient.indexOf(
                "private <T> T identifyExactKwp(");
        int exactEnd = elmClient.indexOf(
                "private String requestWithNoDataRepeats(", exactStart);
        String exact = elmClient.substring(exactStart, exactEnd);
        check(exactStart >= 0
                && exact.indexOf("10C0") >= 0
                && exact.indexOf("2180") > exact.indexOf("10C0")
                && !exact.contains("cleanKwpReset")
                && !exact.contains("rawCommand")
                && exact.contains("isSessionOpen(session, identResponse)"),
                "10C0 depois 2180 mesma sessao sem ATPC entre");
        check(ElmTransport.isSessionOpen("50C0", "6180")
                && !ElmTransport.isSessionOpen("50C0", "NO DATA")
                && !ElmTransport.isSessionOpen("NO DATA", "6180")
                && ElmTransport.isIsolatedNoData("BUS INIT: OK | NO DATA")
                && !ElmTransport.isIsolatedNoData("50C0"),
                "sessao aberta so 50C0 e 6180; NO DATA isolado");
        check(elmClient.contains("requestWithNoDataRepeats(")
                && elmClient.contains("NO DATA isolado; repetindo pedido ")
                && elmClient.contains("sem reinicializar")
                && elmClient.contains("resposta completa <= "),
                "NO DATA repete 1-2x e registra resposta completa ATH1");
        check(elmClient.contains("fastInitUnsupported = true")
                && elmClient.contains("ATFI recusado (?); nao repetir")
                && elmClient.contains("primeiro pedido inicia")
                && elmClient.contains("BUS INIT OK; 10C0 depois 2180"),
                "ATFI ? nao repete nesta conexao, pedido inicia barramento");
        check(elmClient.contains("private String v42Request(")
                && elmClient.contains("private String uchRequest(")
                && elmClient.contains("cabecalho")
                && elmClient.contains("kwpRequest(v42Address")
                && elmClient.contains("kwpRequest(\"26\""),
                "pedidos seguintes trocam cabecalho pelo tamanho");
        // Auditoria completa 1.4.4: respostas reais dos prints e
        // classificacao de eco/cabecalho/checksum/atraso.
        check(ElmTransport.protocolNumberValue("A5") == 5
                && ElmTransport.protocolNumberValue("ATDPN\rA5") == 5
                && ElmTransport.protocolNumberValue("ATDPN A6") == 6
                && ElmTransport.protocolNumberValue("5") == 5,
                "ATDPN com eco nao vira protocolo errado");
        check(!ElmTransport.isAdapterRefusal("CAN ERROR")
                && !ElmTransport.isAdapterRefusal("BUS INIT: ERROR")
                && ElmTransport.isAdapterRefusal("?")
                && ElmTransport.isAdapterRefusal("ERROR")
                && ElmTransport.isStaleBusResponse("CAN ERROR")
                && ElmTransport.isStaleBusResponse("SEARCHING...")
                && ElmTransport.isStaleBusResponse("UNABLE TO CONNECT"),
                "CAN ERROR atrasado nao e sem suporte a ATSP5");
        check(ElmTransport.isBusInitOk("BUS INIT: OK")
                && ElmTransport.isBusInitOk("ATSI\rBUS INIT: OK")
                && ElmTransport.isBusInitOk("BUS INIT: OK | NO DATA")
                && !ElmTransport.isBusInitOk("BUS INIT: ERROR")
                && !ElmTransport.isBusInitOk("?"),
                "BUS INIT OK precede NO DATA combinado");
        check(ElmTransport.isUsableResponse(
                        "SEARCHING...\r41009E3EB811", "4100")
                && !ElmTransport.isUsableResponse(
                        "SEARCHING... OK NO DATA", "4100")
                && !ElmTransport.isUsableResponse("CAN ERROR", "4100"),
                "OBD2 real A5/4100 e falhas distinguidas");
        check(ObdParser.pidValue(
                        "010C\r84 F1 7A 41 0C 0C 80 C8", 0x0C) == 800.0,
                "OBD2 eco/cabecalho/espacos/checksum");
        check(ObdParser.pidValue(
                        "SEARCHING...\r84 F1 7A 41 0C 0B B8 FF", 0x0C) == 750.0
                && ObdParser.pidValue(
                        "84F17A410C0BB8FF", 0x0C) == 750.0
                && ObdParser.pidValue(
                        "84 F1 7A 41 0C 0B B8 00", 0x0C) == null,
                "RPM 750 KWP cabecalho/checksum valido");
        // Motor desligado: quadro valido de 0 rpm e 0; quadro
        // KWP com comprimento errado ou 41 0C dentro de outro
        // payload nao vira RPM falso (222 fixo no carro).
        check(ObdParser.pidValue(
                        "84 F1 7A 41 0C 00 00 3C", 0x0C) == 0.0
                && ObdParser.pidValue(
                        "86 F1 7A 41 0C 03 78 00 00", 0x0C) == null
                && ObdParser.pidValue(
                        "41 00 41 0C 03 78", 0x0C) == null
                && ObdParser.pidValue(
                        "7E8 04 41 0C 00 00", 0x0C) == 0.0
                && ObdParser.pidValue(
                        "7E804410C0000", 0x0C) == 0.0,
                "RPM desligado 0 e quadro invalido recusado");
        check(Math.abs(ObdParser.pidValue(
                        "84 F1 7A 41 14 5A 80 1E", 0x14) - 0.45) < 0.001
                && Math.abs(ObdParser.pidValue(
                        "84 F1 7A 41 15 5A 80 1F", 0x15) - 0.45) < 0.001,
                "sondas 0114/0115 KWP cabecalho/checksum");
        String identKwp = "2180\r9A F1 7A 61 80 31 32 33 34 35 06 "
                + "50 49 56 36 37 38 39 30 00 2A 00 99 00 00 01 01 01 00 7F";
        check(DdtDefinition.parseIdentification(identKwp) != null
                && DdtDefinition.parseIdentification(identKwp).diagVersion == 6,
                "V42 6180 KWP cabecalho/length/checksum");
        String uchKwp = "2180\r98 F1 26 61 80 00 00 00 00 00 08 "
                + "30 30 31 00 00 00 00 00 05 22 05 00 00 00 00 00 00 00 00 00 55";
        check(UchCatalog.parseIdentification(uchKwp) != null
                && UchCatalog.parseIdentification(uchKwp).matches(),
                "UCH 6180 KWP cabecalho/length/checksum");
        check(elmClient.contains("resyncAdapter(")
                && elmClient.contains("adapterCommand(\"ATPC\", false)")
                && elmClient.contains("rawCommand(\"ATWS\", 5000)")
                && elmClient.contains("adapterFormatting(false)")
                && elmClient.contains("adapterFormatting(headers)")
                && elmClient.contains("diagnosticAdapterFormatting(")
                && elmClient.contains("adapterCommand(\"ATAL\", false)")
                && elmClient.contains("adapterCommand(\"AT IIA 33\", false)")
                && elmClient.contains("exitUchSession()")
                && elmClient.contains("boolean startAttempted")
                && elmClient.contains("boolean sessionOpened"),
                "auditoria drenagem/ATPC/ATWS/formatacao/sessoes");
        check(!elmClient.contains("new String[]{\"ATFI\", \"AT SI\", \"direto\"}")
                && elmClient.contains("new String[]{\"ATFI\", \"direto\"}")
                && elmClient.contains("new String[]{\"AT SI\", \"direto\"}"),
                "clone sem ATFI nao usa ATSI em protocolo rapido");

        // Auditoria 3.1.22 A/B/C/D/E.
        check(elmClient.contains("20000L")
                && elmClient.contains("sendAtAdaptive(cmd, false, label, attempts,")
                && elmClient.contains("so lembra apos compacta E espacada")
                && mainActivity.contains("tentativa manual libera nova leitura V42"),
                "auditoria timeout espacada recusado manual");
        // 3.1.21: variacoes de keyword check removidas.
        check("AT FI".equals(ElmTransport.spacedAtCommand("ATFI"))
                && "AT SI".equals(ElmTransport.spacedAtCommand("ATSI"))
                && "AT IIA 26".equals(
                        ElmTransport.spacedAtCommand("ATIIA26"))
                && "AT SH 82 26 F1".equals(
                        ElmTransport.spacedAtCommand("ATSH8226F1"))
                && "AT WM 81 26 F1 3E".equals(
                        ElmTransport.spacedAtCommand("ATWM8126F13E")),
                "comandos espacados clone UCH/motor");
        check(!ElmTransport.isAdapterOk("1:-- 2:--")
                && ElmTransport.isAdapterOk("OK")
                && ElmTransport.isAdapterOk("KBusBaud=10400 OK")
                && !ElmTransport.isAdapterOk("?")
                && !ElmTransport.isAdapterOk("BUS INIT: ERROR"),
                "consulta nao conta, so OK aplica");
        check(!elmClient.contains("KW0")
                && elmClient.contains("slowInitUnsupported")
                && elmClient.contains("fastInitUnsupported")
                && elmClient.contains("finalKwpFailure("),
                "sem variacoes keyword; capacidades lembradas");
        check(elmClient.contains("resposta completa")
                && elmClient.contains("finalKwpFailure"),
                "erro curto, log completo no diagnostico");

        // Clone real: so responde se o comprimento KWP bater.
        // 81<alvo>F1 truncava 2180; 82<alvo>F1 e o quadro certo.
        check("8126F1".equals(ElmTransport.kwpHeader("26", "3E"))
                && "8226F1".equals(ElmTransport.kwpHeader("26", "2180"))
                && "8226F1".equals(ElmTransport.kwpHeader("26", "10C0"))
                && "8226F1".equals(ElmTransport.kwpHeader("26", "1081"))
                && "8326F1".equals(ElmTransport.kwpHeader("26", "300100"))
                && "8426F1".equals(
                        ElmTransport.kwpHeader("26", "3BD00102"))
                && "817AF1".equals(ElmTransport.kwpHeader("7A", "3E"))
                && "827AF1".equals(ElmTransport.kwpHeader("7A", "2180"))
                && "837AF1".equals(ElmTransport.kwpHeader("7A", "300100"))
                && "AT SH 82 26 F1".equals(
                        ElmTransport.kwpHeaderCommand("26", "2180"))
                && "AT SH 82 7A F1".equals(
                        ElmTransport.kwpHeaderCommand("7A", "2180")),
                "cabecalho dinamico pedidos seguintes pelo tamanho");
        check(elmClient.contains("currentKwpHeader")
                && elmClient.contains("ATAL")
                && elmClient.contains("BUS INIT: OK | NO DATA"),
                "ATAL e troca ATSH so quando tamanho muda");

        // Modelo Car Scanner: perfil Renault, conectar ->
        // protocolo -> dados ao vivo/falhas -> modulos.
        check(mainActivity.contains("Perfil Renault")
                && mainActivity.contains("1 Adaptador")
                && mainActivity.contains("Dados ao vivo/Falhas")
                && mainActivity.contains("\"Dados ao vivo\"")
                && mainActivity.contains("\"Ler falhas\"")
                && mainActivity.contains("elm.readFaults()")
                && mainActivity.contains("showSection(0)"),
                "fluxo conectar protocolo dados falhas modulos");
        check(elmClient.contains("public String[] readFaults()")
                && elmClient.contains("obdExpectedPrefix"),
                "le falhas 03/07");

        check(java.util.Arrays.equals(
                        ElmTransport.genericObdInitCommands(),
                        new String[]{"ATZ", "ATE0", "ATH1",
                                "ATSP0", "ATM0", "ATS0", "ATAT1",
                                "ATAL", "ATST64"})
                && java.util.Arrays.equals(
                        ElmTransport.renaultKwpExactSetupCommands("7A"),
                        new String[]{"ATH1", "ATSH827AF1",
                                "ATWM817AF13E", "ATIB10", "ATSTFF",
                                "ATSP5", "ATIIA7A"})
                && elmClient.contains("genericObdInitCommands()"),
                "interoperabilidade OBD2 e exata motor");

        check("010C1".equals(ElmTransport.obdMode01Request("010C", true))
                && "01141".equals(ElmTransport.obdMode01Request("0114", true))
                && "010C".equals(ElmTransport.obdMode01Request("010C", false))
                && "03".equals(ElmTransport.obdMode01Request("03", true))
                && elmClient.contains("obdMode01Request(cmd, kwp)"),
                "perfil KWP resposta unica modo 01 com fallback");

        // Regressao 2.5.0: print real UCH NO DATA em todas as
        // tentativas. Erro curto, sem culpar adaptador e sem lista
        // gigante na UI; log completo continua no diagnostico.
        check(!elmClient.contains("PIC18F25K80")
                && !elmClient.contains("vLinker")
                && !mainActivity.contains("PIC18F25K80")
                && !mainActivity.contains("vLinker")
                && elmClient.contains("Sem resposta da ")
                && elmClient.contains("Última resposta: ")
                && elmClient.contains("Abra Terminal / log.")
                && elmClient.contains("lastIdentificationResponse(")
                && !elmClient.contains("Tentativas: \" + attempts"),
                "erro curto UCH/motor sem culpar adaptador");
        // AutoIdent: definicao CAN x conexao K-line; sem
        // correspondencia, atuadores bloqueados.
        check(elmClient.contains("AutoIdent definicao")
                && elmClient.contains("6180 lido: ")
                && elmClient.contains("correspondencia: ")
                && elmClient.contains("atuadores bloqueados")
                && elmClient.contains("nao corresponde ao AutoIdent"),
                "AutoIdent comparado, bloqueia sem correspondencia");
        // Item 9: contexto nos cartoes existentes de ajuste.
        check(DataSnapshot.fuelTrimContext(750.0, 14.1, 90.0, 0.0)
                        .contains("RPM 750")
                && DataSnapshot.fuelTrimContext(750.0, 14.1, 90.0, 0.0)
                        .contains("Motor quente em marcha lenta")
                && DataSnapshot.fuelTrimContext(750.0, 14.1, 62.0, 0.0)
                        .contains("Motor não quente")
                && DataSnapshot.fuelTrimContext(2500.0, 14.1, 90.0, 0.0)
                        .contains("Fora da marcha lenta")
                && DataSnapshot.fuelTrimContext(null, null, null, null)
                        .contains("ajuste não interpretável")
                && mainActivity.contains("fuelTrimContextViews")
                && mainActivity.contains("sensor.pid == 0x06"),
                "ajuste combustivel com RPM tensao temperatura e aviso");
        // Item 9 nos alertas: moderado e critico mostram RPM,
        // tensao e temperatura e pedem repetir quente em lenta.
        java.util.Map<Integer, Double> moderateTrim =
                new java.util.HashMap<>();
        moderateTrim.put(0x0C, 750.0);
        moderateTrim.put(0x05, 62.0);
        moderateTrim.put(0x06, 8.0);
        moderateTrim.put(0x07, 14.0);
        String moderateAlert = alertText(
                DiagnosticInterpreter.interpret(moderateTrim,
                        java.util.Collections.<String>emptyList(),
                        java.util.Collections.<String>emptyList(), 14.1),
                "Ajuste desviado");
        java.util.Map<Integer, Double> criticalTrim =
                new java.util.HashMap<>(moderateTrim);
        criticalTrim.put(0x06, 12.0);
        criticalTrim.put(0x07, 16.0);
        String criticalAlert = alertText(
                DiagnosticInterpreter.interpret(criticalTrim,
                        java.util.Collections.<String>emptyList(),
                        java.util.Collections.<String>emptyList(), 14.1),
                "Ajuste muito desviado");
        check(moderateAlert.contains("RPM 750")
                && moderateAlert.contains("Tensão 14,10 V")
                && moderateAlert.contains("Temperatura 62 °C")
                && moderateAlert.contains(
                        "Repetir com o motor quente em marcha lenta"),
                "alerta moderado ajuste com contexto e repetir quente");
        check(criticalAlert.contains("RPM 750")
                && criticalAlert.contains("Tensão 14,10 V")
                && criticalAlert.contains("Temperatura 62 °C")
                && criticalAlert.contains(
                        "Repetir com o motor quente em marcha lenta"),
                "alerta critico ajuste com contexto e repetir quente");
        // Terminal manual somente leitura.
        for (String terminalAllowed : new String[]{"AT", "ATI", "ATRV",
                "ATDP", "ATDPN", "ATSP5", "ATSP4", "ATSH8226F1",
                "AT SH 82 26 F1", "ATIIA26", "ATFI", "ATSI", "ATPC",
                "ATWM8126F13E", "0100", "010C", "020C00", "03", "07",
                "0902", "2180", "21D0", "22F190", "3E", "3E00",
                "3E01", "10C0", "1081", "21 80"}) {
            check(TerminalPolicy.isAllowed(terminalAllowed),
                    "terminal permite leitura " + terminalAllowed);
        }
        for (String terminalBlocked : new String[]{"04", "14FF00", "2701",
                "2800", "2EF19000", "2F0000", "300100", "310100",
                "3BD00102", "1101", "3400", "3600", "8501", "1001",
                "1085", "ATPP0AFF",
                "ATWM8226F13BD0"}) {
            check(!TerminalPolicy.isAllowed(terminalBlocked)
                    && TerminalPolicy.BLOCKED_MESSAGE.equals(
                            TerminalPolicy.check(terminalBlocked).message),
                    "terminal bloqueia escrita " + terminalBlocked);
        }
        for (String terminalInvalid : new String[]{"", "XYZ", "218", "21ZZ",
                "218000", "22F1", "010C00", "01", "09",
                "AT SH!", "2180;10C0"}) {
            check(!TerminalPolicy.isAllowed(terminalInvalid)
                    && TerminalPolicy.INVALID_MESSAGE.equals(
                            TerminalPolicy.check(terminalInvalid).message),
                    "terminal invalido " + terminalInvalid);
        }
        check(TerminalPolicy.check("atfi").timeoutMs == 15000L
                && TerminalPolicy.check("2180").timeoutMs == 10000L
                && "ATSH8226F1".equals(TerminalPolicy.check(
                        "at sh 82 26 f1").command),
                "terminal timeout e normalizacao");
        AsyncLogBuffer asyncLog = new AsyncLogBuffer();
        asyncLog.log("linha 1");
        asyncLog.log("linha 2\nlinha 3");
        AsyncLogBuffer.Drain firstDrain = asyncLog.drain();
        asyncLog.log("linha 4");
        AsyncLogBuffer.Drain secondDrain = asyncLog.drain();
        check(firstDrain.reset
                && firstDrain.text.contains("linha 1")
                && firstDrain.text.contains("linha 3")
                && !secondDrain.reset
                && "linha 4\n".equals(secondDrain.text),
                "log assincrono drena em lote com append");
        for (int i = 0; i < 500; i++) asyncLog.log("extra " + i);
        AsyncLogBuffer.Drain trimmedDrain = asyncLog.drain();
        check(trimmedDrain.reset
                && asyncLog.lineCount()
                        == AsyncLogBuffer.MAX_UI_LINES
                && !trimmedDrain.text.contains("linha 1")
                && trimmedDrain.text.contains("extra 499")
                && AsyncLogBuffer.FLUSH_INTERVAL_MS == 300L,
                "log assincrono ring buffer 400 linhas");
        asyncLog.clear();
        check(asyncLog.lineCount() == 0
                && asyncLog.snapshot().isEmpty(),
                "log assincrono limpar");
        check(mainActivity.contains("\"Terminal\"")
                && mainActivity.contains("showModule(4)")
                && mainActivity.contains("\"Terminal / log\"")
                && mainActivity.contains("\"Enviar\"")
                && mainActivity.contains("\"Copiar log\"")
                && mainActivity.contains("\"Limpar\"")
                && mainActivity.contains("sendTerminalCommand()")
                && mainActivity.contains("elm.terminalCommand(cmd)")
                && mainActivity.contains("TerminalPolicy.check(raw)")
                && mainActivity.contains("copyTerminalLog()")
                && mainActivity.contains("clearTerminalLog()")
                && mainActivity.contains("refreshTerminalLog()")
                && elmClient.contains("public String terminalCommand(")
                && elmClient.contains(
                        "TerminalPolicy.requireAllowed(rawCmd)"),
                "aba Terminal com enviar/copiar/limpar/log");
        check(mainActivity.contains("terminalConnectionStatusView")
                && mainActivity.contains("applyHeaderVisibility()")
                && mainActivity.contains("currentModule == 4")
                && !mainActivity.contains(
                        "Somente leitura: AT e pedidos de leitura")
                && !mainActivity.contains("Um comando por vez."),
                "pagina Terminal inteira so status terminal log");
        String backgroundService;
        String manifest;
        try {
            backgroundService = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/"
                                            + "BackgroundConnectionService.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            manifest = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get(
                            "app/src/main/AndroidManifest.xml")),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError("FALHOU: ler servico/manifest", e);
        }
        check(mainActivity.contains(
                        "BackgroundConnectionService.elm(this::appendLog)")
                && mainActivity.contains(
                        "BackgroundConnectionService.start(this)")
                && mainActivity.contains(
                        "Conexão mantida em segundo plano")
                && !mainActivity.contains("io.shutdownNow()")
                && backgroundService.contains("startForeground(")
                && backgroundService.contains(
                        "FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE")
                && backgroundService.contains("ACTION_DISCONNECT")
                && manifest.contains(
                        "FOREGROUND_SERVICE_CONNECTED_DEVICE")
                && manifest.contains("POST_NOTIFICATIONS")
                && manifest.contains("android:stopWithTask=\"false\""),
                "conexao mantida em segundo plano com notificacao");
        check(mainActivity.contains("terminalSendButton.setEnabled(enabled);")
                && mainActivity.contains("Pausando leitura e enviando ")
                && mainActivity.contains("if (pauseLive) elm.restoreSafeTiming();"),
                "terminal envia pausando leitura continua");
        check(mainActivity.contains("terminalLogHeightDp()")
                && mainActivity.contains("screenDp - 455")
                && !mainActivity.contains("dp(620)"),
                "terminal cabe na tela sem rolagem da pagina");
        check(mainActivity.contains("logBuffer.log(line)")
                && mainActivity.contains("AsyncLogBuffer.FLUSH_INTERVAL_MS")
                && mainActivity.contains("terminalLogView.append(drain.text)")
                && mainActivity.contains("DataSnapshot.csv(samplesCopy, v42Copy)"),
                "log com throttle e CSV fora da UI");
        check(mainActivity.contains("onTerminalLogTouch(action)")
                && mainActivity.contains("terminalLogPaused = true")
                && mainActivity.contains("terminalLogPendingReset")
                && mainActivity.contains("terminalLogPendingAppend")
                && mainActivity.contains("resumeTerminalLog()")
                && mainActivity.contains("terminalLogAtBottom()")
                && mainActivity.contains(
                        "if (!terminalLogPaused) {\n"
                        + "                    terminalScroll.fullScroll"),
                "log pausa ao tocar e so retoma no fim");
        check(mainActivity.contains(
                        "Sem resposta nova nao ha leitura")
                && !mainActivity.contains(
                        "if (!publishEach) lastValues.remove(pid)"),
                "sem resposta remove valor velho na leitura continua");
        check(elmClient.contains("attemptDone")
                && elmClient.contains("canal 1 alternativo")
                && elmClient.contains("createInsecureRfcommSocket")
                && elmClient.contains("sleepChecked(1500)")
                && elmClient.indexOf("\"normal\"")
                        < elmClient.indexOf("\"alternativo\"")
                && !elmClient.contains("if (!connected && socket == candidate)"),
                "SPP vigia por tentativa e fallback canal 1");

        String sanitized = ElmTransport.sanitizeLog(
                "> 2180\n< 6180\nMAC AA:BB:CC:DD:EE:FF\n"
                        + "1234567890ABCDEF1234567890ABCDEF1234567890ABCDEF1234567890ABCDEF1");
        check(sanitized.contains("> 2180")
                && !sanitized.contains("AA:BB:CC")
                && sanitized.contains("[resposta longa removida]"),
                "log diagnostico sem identificadores");
        // ZIPs enviados: CAN v02 explicito com identificacao
        // obrigatoria; OBD2 generico com apagar falhas confirmado.
        check(java.util.Arrays.equals(
                        ElmTransport.canActuatorInitCommands(),
                        new String[]{"ATZ", "ATE0", "ATL0", "ATS0",
                                "ATH1", "ATSP6", "ATSH7E0",
                                "ATCRA7E8"})
                && elmClient.contains("identifyV42CanZip(")
                && elmClient.contains("checkedIdentification(definition, response,")
                && elmClient.contains("\"CAN 7E0/7E8\""),
                "CAN 7E0/7E8 do ZIP v02 com 2180 obrigatorio");
        check(CommandPolicy.isAllowed("010C")
                && CommandPolicy.isAllowed("0105")
                && CommandPolicy.isAllowed("010D")
                && CommandPolicy.isAllowed("010B")
                && CommandPolicy.isAllowed("010F")
                && CommandPolicy.isAllowed("03")
                && !CommandPolicy.isAllowed("04")
                && elmClient.contains("public String clearFaults()")
                && mainActivity.contains("\"Apagar falhas OBD2\"")
                && mainActivity.contains("confirmClearFaults()")
                && mainActivity.contains("updater.currentVersionName()")
                && !mainActivity.contains("D4D V42 • 3.")
                && mainActivity.contains("liveWanted = true;")
                && mainActivity.contains("startLive();")
                && mainActivity.contains("supportedPids = ObdParser.supportedPids(init.supported, 0);")
                && mainActivity.contains("updateModelStatusLabel")
                && mainActivity.contains("localModelFailed")
                && !mainActivity.contains("onlineModel")
                && mainActivity.contains("bringModelLayersToFront")
                && mainActivity.contains("checkForUpdate")
                && mainActivity.contains("v -> checkForUpdate(true)")
                && mainActivity.contains("Verificando atualização")
                && mainActivity.contains("Erro ao verificar atualização")
                && mainActivity.contains("model3d/poster.png")
                && mainActivity.contains("AndroidLocalModel")
                && mainActivity.contains("modelMarkerVisible")
                && !mainActivity.contains("car3d.setVisibility(View.VISIBLE)"),
                "OBD2 generico PIDs/falhas e apagar confirmado");

        check(!mainActivity.contains("313c05fa917f451eae848dd361404a85")
                && mainActivity.contains("loadLocalModel()")
                && !mainActivity.contains("loadOnlineModel()")
                && mainActivity.contains("sandero.local/model3d/index.html")
                && mainActivity.contains("shouldInterceptRequest")
                && mainActivity.contains("updateModelMarker()")
                && mainActivity.contains("refreshModelOverlay")
                && mainActivity.contains("tonielpro520 • CC BY 4.0")
                && !mainActivity.contains("Modelo offline")
                && !mainActivity.contains("ADDITIONAL_TANK"),
                "somente GLB local sem embed, credito CC-BY, sem rotulo offline/tanque");
        // Auditoria externa 2.7.0: origem/endereco/allowlist.
        check(DdtDefinition.DEFINITION_SOURCE.contains("V42_2A_56_V05")
                && UchCatalog.DEFINITION_SOURCE.contains(
                        "UCH_transv_7_1_20130122T095956"),
                "origem definicoes embutidas");
        String identWrongAddr = "2180\r98 F1 26 61 80 31 32 33 34 35 06 "
                + "50 49 56 36 37 38 39 30 00 2A 00 99 00 00 01 01 01 00 7F";
        check(DdtDefinition.parseIdentification(identWrongAddr, "7A") == null,
                "6180 de outro endereco nao libera motor");
        String uchWrongAddr = "2180\r98 F1 7A 61 80 00 00 00 00 00 08 "
                + "30 30 31 00 00 00 00 00 05 22 05 00 00 00 00 00 00 00 00 00 55";
        check(UchCatalog.parseIdentification(uchWrongAddr, "26") == null,
                "6180 de outro endereco nao libera UCH");
        check("3BD0040201".equals(UchCatalog.requireConfigWrite(
                        UchCatalog.Config.AUTO_LOCK, true))
                && "3BD12708".equals(UchCatalog.requireParameterWrite(
                        UchCatalog.Parameter.AUTO_LOCK_SPEED, 8)),
                "allowlist escrita UCH exata");
        boolean uchWriteBlocked = false;
        try {
            UchCatalog.requireParameterWrite(
                    UchCatalog.Parameter.WIPER_RESUME, 1);
        } catch (IllegalArgumentException e) { uchWriteBlocked = true; }
        check(uchWriteBlocked, "parametro escala incerta bloqueado");

        // Ponto 1: definicoes DDT completas incorporadas como assets.
        check(args.length == 1, "diretorio de assets informado ao teste");
        try {
            java.io.File assets = new java.io.File(args[0]);
            EmbeddedDefinitions embedded = EmbeddedDefinitions.load(
                    path -> new java.io.FileInputStream(
                            new java.io.File(assets, path)));
            check("V42_2A_56_V05".equals(embedded.motor.ecuName)
                    && embedded.motor.requestCount == 636
                    && embedded.motor.dataCount == 836
                    && embedded.motor.layoutScreenCount > 0,
                    "asset V42 completo parseado");
            check("UCH transv 7_1".equals(embedded.uch.ecuName)
                    && "26".equals(embedded.uch.address)
                    && embedded.uch.requestCount == 111
                    && embedded.uch.dataCount == 264
                    && embedded.uch.layoutScreenCount > 0,
                    "asset UCH completo parseado");
            check(embedded.motorDefinition.v42Compatible
                    && embedded.motorDefinition.executableCount() == 13
                    && embedded.validatedV42Sensors
                            == V42SensorCatalog.ALL.length
                    && embedded.validatedUchRequests > 0,
                    "catalogos validados contra assets DDT");
            check(!embedded.logLines().toString()
                    .contains("falta definicao"),
                    "sem mensagem de falta de definicao");
        } catch (Exception e) {
            throw new AssertionError("assets DDT incorporados: " + e, e);
        }
        System.out.println("OK: " + checks + " verificacoes do parser/catalogo passaram.");
    }


    /** Fixture sintetica minima: so a estrutura que o parser confere. */
    private static String syntheticV42Json() {
        return "{"
            + "\"ecuname\":\"V42_2A_99_V05\","
            + "\"autoidents\":["
            + "{\"diagversion\":\"4\",\"supplier\":\"PIV\","
            + "\"soft\":\"002A\",\"version\":\"0099\"},"
            + "{\"diagversion\":\"6\",\"supplier\":\"PIV\","
            + "\"soft\":\"002A\",\"version\":\"0099\"}],"
            + "\"obd\":{\"protocol\":\"CAN\",\"send_id\":\"7E0\","
            + "\"recv_id\":\"7E8\",\"baudrate\":10400,"
            + "\"funcaddr\":\"7A\",\"funcname\":\"ECM\"},"
            + "\"requests\":["
            + "{\"name\":\"StartDiagnosticSession.ExtendedDiagnostic\","
            + "\"sentbytes\":\"10C0\",\"replybytes\":\"50C0\","
            + "\"minbytes\":2,\"manualsend\":true},"
            + "{\"name\":\"StartDiagnosticSession.Default\","
            + "\"sentbytes\":\"1081\",\"replybytes\":\"5081\","
            + "\"minbytes\":2,\"manualsend\":true},"
            + "{\"name\":\"TesterPresent.WithResponse\","
            + "\"sentbytes\":\"3E01\",\"replybytes\":\"7E\","
            + "\"minbytes\":1},"
            + "{\"name\":\"DataRead.Identification.RenaultR2\","
            + "\"sentbytes\":\"2180\",\"replybytes\":\"6180\","
            + "\"minbytes\":26,\"receivebyte_dataitems\":{"
            + "\"DiagnosticIdentificationCode\":{\"firstbyte\":8},"
            + "\"SupplierNumber.ITG\":{\"firstbyte\":9},"
            + "\"SoftwareNumber\":{\"firstbyte\":17},"
            + "\"EditionNumber\":{\"firstbyte\":19}}},"
            + "{\"name\":\"Output Control\",\"sentbytes\":\"300000\","
            + "\"replybytes\":\"700000\",\"minbytes\":3,"
            + "\"manualsend\":true,\"deny_sds\":[\"nosds\"],"
            + "\"sendbyte_dataitems\":{"
            + "\"Output Temporary Control List\":{\"firstbyte\":2},"
            + "\"Output Control Command\":{\"firstbyte\":3}},"
            + "\"receivebyte_dataitems\":{"
            + "\"Output Temporary Control List-answer\":{\"firstbyte\":2},"
            + "\"Output Control Status\":{\"firstbyte\":3}}}"
            + "],"
            + "\"data\":{"
            + "\"SupplierNumber.ITG\":{\"bytescount\":3,"
            + "\"bytesascii\":true},"
            + "\"SoftwareNumber\":{\"bytescount\":2},"
            + "\"EditionNumber\":{\"bytescount\":2},"
            + "\"Output Control Command\":{\"lists\":{"
            + "\"0\":\"Start Temporary\",\"1\":\"Status\",\"17\":\"Stop\"}},"
            + "\"Output Control Status\":{\"lists\":{"
            + "\"1\":\"Running\",\"2\":\"Stopped\","
            + "\"17\":\"Manually Stopped\",\"18\":\"Stopped abnormally\","
            + "\"32\":\"Conditions not fulfilled\","
            + "\"34\":\"Uncoherent tool request\"}},"
            + "\"Output Temporary Control List\":{\"lists\":{"
            + "\"1\":\"Electronic throttle (gasoline)\","
            + "\"2\":\"Relay fuel pump\",\"3\":\"Relay Fan 1\","
            + "\"4\":\"Relay Fan 2\",\"32\":\"Canister drain valve\","
            + "\"53\":\"Fuel injector 1\",\"54\":\"Fuel injector 2\","
            + "\"55\":\"Fuel injector 3\",\"56\":\"Fuel injector 4\","
            + "\"39\":\"Relay Cilm AC out\",\"68\":\"PTC Body heater relay 1\","
            + "\"69\":\"PTC Body heater relay 2\",\"70\":\"PTC Body heater relay 3\","
            + "\"73\":\"Additional Tank Pump\",\"80\":\"Electrovalve PWM of Additional Tank\"}},"
            + "\"Output Temporary Control List-answer\":{\"lists\":{"
            + "\"1\":\"Electronic throttle (gasoline)\","
            + "\"2\":\"Relay fuel pump\",\"3\":\"Relay Fan 1\","
            + "\"4\":\"Relay Fan 2\",\"32\":\"Canister drain valve\","
            + "\"53\":\"Fuel injector 1\",\"54\":\"Fuel injector 2\","
            + "\"55\":\"Fuel injector 3\",\"56\":\"Fuel injector 4\","
            + "\"39\":\"Relay Cilm AC out\",\"68\":\"PTC Body heater relay 1\","
            + "\"69\":\"PTC Body heater relay 2\",\"70\":\"PTC Body heater relay 3\","
            + "\"73\":\"Additional Tank Pump\",\"80\":\"Electrovalve PWM of Additional Tank\"}}"
            + "}}";
    }

    private static String alertText(
            java.util.List<DiagnosticInterpreter.Alert> alerts,
            String title) {
        for (DiagnosticInterpreter.Alert a : alerts) {
            if (a.title.equals(title)) return a.toText();
        }
        return "";
    }

    private static boolean hasAlert(
            java.util.List<DiagnosticInterpreter.Alert> alerts, String part) {
        for (DiagnosticInterpreter.Alert a : alerts) {
            if (a.title.contains(part)) return true;
        }
        return false;
    }

    private static void close(Double actual, double expected, String label) {
        check(actual != null && Math.abs(actual - expected) < 0.01,
                label + " esperado=" + expected + " obtido=" + actual);
    }

    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError("FALHOU: " + label);
    }

    static void testMileageFixes() {
        java.util.List<MileageLog.Record> in = new java.util.ArrayList<>();
        in.add(new MileageLog.Record(1, "2026-12-24", 12.5, "a;\"b\" C:\\nova\nfim"));
        check(MileageLog.decode(MileageLog.encode(in)).get(0).note
                .equals(in.get(0).note), "km: barra preservada");
        java.util.List<MileageLog.Record> out = MileageLog.parseImport(
                MileageLog.csv(100, in), "2026-12-25", 5);
        check(out.size() == 1 && out.get(0).note.equals(in.get(0).note),
                "km: CSV ida e volta");
        check(MileageLog.parseImport("Infinity;x", "2026-12-25", 1).isEmpty(),
                "km: infinito recusado");
    }

    static void testChartSeries() {
        // Vazio honesto: sem amostras, sem estatística inventada.
        ChartSeries.Series empty = ChartSeries.fromObd(
                new java.util.ArrayList<>(), 0x0C);
        check(empty.isEmpty() && empty.count() == 0, "grafico vazio");
        check(Double.isNaN(empty.current) && Double.isNaN(empty.min),
                "grafico vazio sem valor");
        check(ChartSeries.fromObd(null, 0x0C).isEmpty(),
                "grafico nulo vazio");

        // OBD2: ignora amostra sem o PID, estatísticas reais.
        java.util.List<DataSnapshot> samples = new java.util.ArrayList<>();
        samples.add(new DataSnapshot(1000, "s",
                java.util.Collections.singletonMap(0x0C, 800.0), ""));
        samples.add(new DataSnapshot(2000, "s",
                java.util.Collections.singletonMap(0x0D, 40.0), ""));
        samples.add(new DataSnapshot(3000, "s",
                java.util.Collections.singletonMap(0x0C, 1000.0), ""));
        samples.add(new DataSnapshot(5000, "s",
                java.util.Collections.singletonMap(0x0C, 900.0), ""));
        ChartSeries.Series rpm = ChartSeries.fromObd(samples, 0x0C);
        check(rpm.count() == 3, "grafico conta so amostras com PID");
        close(rpm.min, 800, "grafico min");
        close(rpm.max, 1000, "grafico max");
        close(rpm.average, 900, "grafico media");
        close(rpm.current, 900, "grafico atual e o ultimo");
        check(rpm.spanMs() == 4000, "grafico periodo");
        check(rpm.axisMin() < rpm.min && rpm.axisMax() > rpm.max,
                "grafico eixo com folga sem cortar");

        // Linha plana: eixo abre em volta do valor.
        java.util.List<DataSnapshot> flat = new java.util.ArrayList<>();
        flat.add(new DataSnapshot(0, "s",
                java.util.Collections.singletonMap(0x14, 0.45), ""));
        flat.add(new DataSnapshot(1000, "s",
                java.util.Collections.singletonMap(0x14, 0.45), ""));
        ChartSeries.Series lambda = ChartSeries.fromObd(flat, 0x14);
        check(lambda.axisMin() < 0.45 && lambda.axisMax() > 0.45,
                "grafico linha plana com escala");

        // V42 formatado pt-BR vira número; estado em texto não.
        close(ChartSeries.parseNumeric("850 µs"), 850, "grafico parse us");
        close(ChartSeries.parseNumeric("0,45 V"), 0.45, "grafico parse V");
        close(ChartSeries.parseNumeric("12.345 mV"), 12345,
                "grafico parse milhar");
        close(ChartSeries.parseNumeric("1.234,5 %"), 1234.5,
                "grafico parse decimal");
        close(ChartSeries.parseNumeric("-3,2 °C"), -3.2,
                "grafico parse negativo");
        check(ChartSeries.parseNumeric("Malha fechada") == null,
                "grafico estado nao vira numero");
        check(ChartSeries.parseNumeric("") == null
                && ChartSeries.parseNumeric(null) == null,
                "grafico parse vazio");

        java.util.List<java.util.Map<String, String>> v42 =
                new java.util.ArrayList<>();
        v42.add(java.util.Collections.singletonMap("2449", "450 mV"));
        v42.add(java.util.Collections.singletonMap("284E", "Malha fechada"));
        v42.add(java.util.Collections.singletonMap("2449", "850 mV"));
        ChartSeries.Series sonda = ChartSeries.fromV42(samples, v42, "2449");
        check(sonda.count() == 2, "grafico V42 so amostras do DID");
        close(sonda.current, 850, "grafico V42 atual");
        check(sonda.firstMs() == 1000 && sonda.lastMs() == 3000,
                "grafico V42 tempos alinhados");

        check(ChartSeries.formatDuration(45000).equals("45 s"),
                "grafico duracao s");
        check(ChartSeries.formatDuration(200000).equals("3 min 20 s"),
                "grafico duracao min");
        check(ChartSeries.formatDuration(3900000).equals("1 h 05 min"),
                "grafico duracao h");
        check(ChartSeries.format(Double.NaN, 0, "rpm").equals("—"),
                "grafico formato sem valor");
        // Auditoria 3.1.9: respostas reais e divergencias corrigidas.
        check(ObdParser.isNoData("CAN ERROR")
                && ObdParser.isNoData("SEARCHING...")
                && ObdParser.isNoData("?")
                && !ObdParser.isNoData("SEARCHING...\r41009E3EB811"),
                "parser erro nao e resposta");
        check(ObdParser.dtcs("43010335000000", 0x03)
                        .equals(java.util.Arrays.asList("P0335"))
                && ObdParser.dtcs("0:43020335\r1:03010000", 0x03).size() == 2,
                "parser DTC padding e multiframe");
        check(!TerminalPolicy.isAllowed("ATMA")
                && !TerminalPolicy.isAllowed("ATBI")
                && !TerminalPolicy.isAllowed("ATFCSD112233")
                && !TerminalPolicy.isAllowed("ATZ")
                && TerminalPolicy.isAllowed("ATSP5")
                && TerminalPolicy.isAllowed("ATSH8226F1"),
                "terminal allowlist fechada AT");
        check(!ObdParser.isNoData("SEARCHING...\r410C0C80")
                && ObdParser.pidValue("SEARCHING...\r410C0C80", 0x0C) == 800.0
                && ElmTransport.isUsableResponse(
                        "NO DATA\r410B64", "410B")
                && ObdParser.supportedPids("41009E3EB811", 0)
                        .containsAll(java.util.Arrays.asList(
                                0x04, 0x05, 0x0B, 0x0C, 0x0D, 0x11)),
                "sensores automaticos ao conectar A5/4100");
        check("2414".equals(V42SensorCatalog.byDid("2414").did)
                && V42SensorCatalog.byDid("242F") == null,
                "borboleta comandada DID setpoint");
        // Atualização igual ao exemplo: tag + APK direto, sem version.json.
        try {
            UpdateManifest up = UpdateManifest.parseGithubRelease(
                    "{\"tag_name\":\"v3.1.7\",\"body\":\"ok\",\"assets\":["
                    + "{\"name\":\"version.json\","
                    + "\"browser_download_url\":\"https://github.com/x/version.json\"},"
                    + "{\"name\":\"sandero-scan-3.1.7.apk\","
                    + "\"browser_download_url\":\"https://github.com/x/sandero-scan-3.1.7.apk\"}]}");
            check(up.versionName.equals("3.1.7")
                    && up.isNewerThan("3.1.6") && !up.isNewerThan("3.1.7")
                    && !up.isNewerThan("3.1.10"),
                    "update versao vem da tag");
            UpdateManifest up312 = UpdateManifest.parseGithubRelease(
                    "{\"tag_name\":\"v3.1.12\",\"assets\":["
                    + "{\"name\":\"sandero-scan-3.1.12.apk\","
                    + "\"browser_download_url\":\"https://github.com/x/sandero-scan-3.1.12.apk\"}]}");
            check(up312.isNewerThan("3.1.10")
                    && up312.isNewerThan("3.1.9")
                    && !up312.isNewerThan("3.1.12")
                    && UpdateManifest.compareVersions("3.1.10", "3.1.9") > 0
                    && UpdateManifest.compareVersions("3.1.12", "3.1.10") > 0,
                    "update 3.1.12 maior que 3.1.10 instalada");
            check(up.apkUrl.endsWith("sandero-scan-3.1.7.apk"),
                    "update baixa APK direto da release");
            boolean noApk = false;
            try { UpdateManifest.parseGithubRelease(
                    "{\"tag_name\":\"v3.1.7\",\"assets\":[]}");
            } catch (java.io.IOException e) { noApk = true; }
            check(noApk, "update release sem APK falha");
            UpdateManifest atom = UpdateManifest.parseReleasesAtom(
                    "<feed><entry><link href=\"https://github.com/"
                    + "antoniociceroara-netizen/Sandero-Scan/releases/"
                    + "tag/v3.1.20\"/></entry><entry><link href=\"https://"
                    + "github.com/antoniociceroara-netizen/Sandero-Scan/"
                    + "releases/tag/v3.1.19\"/></entry></feed>");
            check(atom.versionName.equals("3.1.20")
                    && atom.apkUrl.equals("https://github.com/"
                            + "antoniociceroara-netizen/Sandero-Scan/"
                            + "releases/download/v3.1.20/"
                            + "sandero-scan-3.1.20.apk"),
                    "update fallback releases.atom download direto");
            UpdateManifest redir = UpdateManifest.parseLatestRedirect(
                    "https://github.com/antoniociceroara-netizen/"
                    + "Sandero-Scan/releases/tag/v3.1.20");
            check(redir.versionName.equals("3.1.20")
                    && redir.assetName.equals("sandero-scan-3.1.20.apk"),
                    "update fallback redirect releases/latest");
            check(UpdateManifest.sameSignatures(
                    new byte[][]{{1, 2, 3}}, new byte[][]{{1, 2, 3}})
                    && !UpdateManifest.sameSignatures(
                    new byte[][]{{1, 2, 3}}, new byte[][]{{1, 2, 4}})
                    && !UpdateManifest.sameSignatures(
                    new byte[0][], new byte[0][]),
                    "update assinatura compara conteudo certificado");
        } catch (java.io.IOException e) {
            check(false, "update release valida: " + e.getMessage());
        }
        try {
            String updater = new String(java.nio.file.Files.readAllBytes(
                    java.nio.file.Paths.get("app/src/main/java/br/com/"
                            + "antonio/sanderoatuadores/AppUpdater.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            int write = updater.indexOf("writeApkToSession(session, apk);");
            int commit = updater.indexOf(
                    "session.commit(pending.getIntentSender());");
            int helper = updater.indexOf(
                    "private static void writeApkToSession(");
            check(write >= 0 && commit > write && helper > commit
                    && updater.contains(
                            "try (InputStream in = conn.getInputStream())")
                    && updater.substring(helper).contains(
                            "try (InputStream in = new FileInputStream(apk);")
                    && updater.substring(helper).contains(
                            "session.fsync(out);")
                    && updater.contains("releases.atom")
                    && updater.contains("releases/latest")
                    && updater.contains("\"User-Agent\"")
                    && updater.contains("application/vnd.github+json")
                    && updater.contains("application/atom+xml")
                    && updater.indexOf("fetchFromApi()")
                            < updater.indexOf("fetchFromAtom()")
                    && updater.indexOf("fetchFromAtom()")
                            < updater.indexOf("fetchFromLatestRedirect()"),
                    "update fecha streams e fallback apos HTTP 403");
        } catch (java.io.IOException e) {
            check(false, "update fonte AppUpdater: " + e.getMessage());
        }
        // Auditoria consolidada 3.1.23: status nao vira hex,
        // fallback 10C0/ATFI, elapsed 50C0->2180, V42 no loop
        // so apos identificado e MAP alto so com motor quente.
        check("6180".equals(DdtDefinition.normalizeHex(
                        "SEARCHING...\rSTOPPED\r6180"))
                && "61D0".equals(DdtDefinition.normalizeHex(
                        "BUS INIT: OK | NO DATA | 61D0"))
                && UchCatalog.stripStatusLines(
                        "SEARCHING\r61D0").contains("61D0")
                && !UchCatalog.stripStatusLines(
                        "SEARCHING\r61D0").contains("SEARCHING"),
                "linhas de status fora do hex DDT/UCH");
        try {
            String elmSrc = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/Elm327Client.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            String mainSrc = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/MainActivity.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            String diagSrc = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/"
                                            + "DiagnosticInterpreter.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            check(elmSrc.contains("\"2180=\", \"10C0=\", \"ATFI=\"")
                    && elmSrc.contains("tempo 50C0->2180 elapsedMs=")
                    && mainSrc.contains(
                            "motorIdentified && liveCycle % 5 == 0")
                    && diagSrc.contains("coolant >= 75"),
                    "auditoria consolidada fallback elapsed loop MAP");
        } catch (java.io.IOException e) {
            check(false, "auditoria consolidada fonte: "
                    + e.getMessage());
        }
        // Guia de melhorias 3.1.25: sanitizacao central, tiers,
        // handshake adaptativo, cache de cabecalho e keep-alive.
        check("827AF16180".equals(ElmTransport.extractCleanHex(
                        "SEARCHING...\rSTOPPED\r82 7A F1 61 80"))
                && "61D0".equals(ElmTransport.extractCleanHex(
                        "BUS INIT: OK | NO DATA | 61D0"))
                && "6180".equals(ElmTransport.extractCleanHex(
                        "0: 61 80\rERROR"))
                && "410C0BB8".equals(ElmTransport.extractCleanHex(
                        "ATSH827AF1\rSEARCHING... 41 0C 0B B8"))
                && ElmTransport.extractCleanHex("?").isEmpty()
                && ElmTransport.extractCleanHex(
                        "UNABLE TO CONNECT\rBUFFER FULL").isEmpty(),
                "extractCleanHex status fora, quadro preservado");
        check("AT SH 82 7A F1".equals(
                        ElmTransport.spacedAtVariant("ATSH827AF1"))
                && "AT SH 82 26 F1".equals(
                        ElmTransport.spacedAtVariant("ATSH8226F1"))
                && "AT WM 81 7A F1 3E".equals(
                        ElmTransport.spacedAtVariant("ATWM817AF13E"))
                && "AT IB 10".equals(
                        ElmTransport.spacedAtVariant("ATIB10"))
                && "AT ST FF".equals(
                        ElmTransport.spacedAtVariant("ATSTFF"))
                && "AT SP 5".equals(
                        ElmTransport.spacedAtVariant("ATSP5"))
                && "AT IIA 7A".equals(
                        ElmTransport.spacedAtVariant("ATIIA7A"))
                && "AT H1".equals(
                        ElmTransport.spacedAtVariant("ATH1")),
                "spacedAtVariant comandos exatos do guia");
        {
            java.util.Set<Integer> tierPids = new java.util.HashSet<>();
            for (int pid : ElmTransport.TIER1_FAST_PIDS) tierPids.add(pid);
            for (int pid : ElmTransport.TIER2_MEDIUM_PIDS) tierPids.add(pid);
            for (int pid : ElmTransport.TIER3_SLOW_PIDS) tierPids.add(pid);
            boolean allCatalog = tierPids.size() == 21;
            for (SensorCatalog.Sensor sensor : SensorCatalog.ALL) {
                allCatalog = allCatalog && tierPids.contains(sensor.pid);
            }
            check(allCatalog
                    && ElmTransport.shouldReadLivePid(0x05, 0)
                    && ElmTransport.shouldReadLivePid(0x0C, 1)
                    && ElmTransport.shouldReadLivePid(0x14, 1)
                    && ElmTransport.shouldReadLivePid(0x15, 2)
                    && !ElmTransport.shouldReadLivePid(0x06, 1)
                    && ElmTransport.shouldReadLivePid(0x06, 3)
                    && !ElmTransport.shouldReadLivePid(0x05, 3)
                    && ElmTransport.shouldReadLivePid(0x05, 10)
                    && ElmTransport.shouldReadLivePid(0x42, 10),
                    "tiers 21 PIDs, RPM/sondas rapidos");
        }
        check(ObdParser.pidValue(
                        "SEARCHING...\r84 F1 7A 41 0C 0B B8 FF", 0x0C)
                        == 750.0
                && UchCatalog.bytesAfter(
                        "STOPPED\r61D0AABB", "61D0") != null,
                "parser PID/UCH com status nao contamina");
        try {
            String elmSrc = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/Elm327Client.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            String mainSrc = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/MainActivity.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            check(elmSrc.contains("private String sendAtAdaptive(")
                    && elmSrc.contains("private String resyncAdapter(")
                    && !elmSrc.contains("out.write('\\r')")
                    && elmSrc.contains("activeHeaderMode")
                    && elmSrc.contains("ensureKwpKeepAlive")
                    && elmSrc.contains("2500L")
                    && elmSrc.contains("kwpSessionAddress")
                    && mainSrc.contains("ElmTransport.shouldReadLivePid"),
                    "guia handshake resync cache keepalive tiers fonte");
        } catch (java.io.IOException e) {
            check(false, "guia melhorias fonte: " + e.getMessage());
        }
        check(java.util.Arrays.equals(
                ElmTransport.fastObdPollingCommands(),
                new String[]{"ATAT2", "ATST19"})
                && java.util.Arrays.equals(
                        ElmTransport.safeObdTimingCommands(),
                        new String[]{"ATAT1", "ATST64"})
                && "AT AT 2".equals(
                        ElmTransport.spacedAtVariant("ATAT2"))
                && "AT ST 19".equals(
                        ElmTransport.spacedAtVariant("ATST19")),
                "timing rapido OBD2 e retorno seguro");
        try {
            String elmSrc = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/Elm327Client.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            String mainSrc = new String(
                    java.nio.file.Files.readAllBytes(
                            java.nio.file.Paths.get(
                                    "app/src/main/java/br/com/antonio/"
                                            + "sanderoatuadores/MainActivity.java")),
                    java.nio.charset.StandardCharsets.UTF_8);
            check(elmSrc.contains("enableFastObdPolling")
                    && elmSrc.contains("restoreSafeTiming")
                    && elmSrc.contains("singleFrameSuffixUnsupported")
                    && elmSrc.contains("NO DATA com timing rapido")
                    && mainSrc.contains("elm.enableFastObdPolling()")
                    && mainSrc.contains("elm.restoreSafeTiming()")
                    && mainSrc.contains("Thread.sleep(15)"),
                    "otimizacao Java sem Kotlin fonte");
        } catch (java.io.IOException e) {
            check(false, "otimizacao fonte: " + e.getMessage());
        }
        check(RenaultCanProfiles.count() == 54
                && RenaultCanProfiles.startCommands().length == 2,
                "54 perfis CAN Renault, sessoes 10C0/1003");
        check(java.util.Arrays.equals(
                ElmTransport.renaultKwpExactSetupCommands("7A"),
                new String[]{"ATH1", "ATSH827AF1", "ATWM817AF13E",
                        "ATIB10", "ATSTFF", "ATSP5", "ATIIA7A"}),
                "exata motor ATIIA7A");
        check(java.util.Arrays.equals(
                ElmTransport.renaultKwpExactSetupCommands("26"),
                new String[]{"ATH1", "ATSH8226F1", "ATWM8126F13E",
                        "ATIB10", "ATSTFF", "ATSP5", "ATIIA26"}),
                "exata UCH ATIIA26");
    }
}
