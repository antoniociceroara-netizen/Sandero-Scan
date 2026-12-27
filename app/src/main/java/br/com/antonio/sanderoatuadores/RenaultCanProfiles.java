package br.com.antonio.sanderoatuadores;

/**
 * Perfis de conexao CAN Renault extraidos do recurso legivel
 * Renault.renault.db do material enviado pelo usuario (54 modulos:
 * arquivo, cabecalho de pedido, cabecalho de resposta, ATST e
 * comando de abertura de sessao). Sao todos CAN moderno
 * (7E0/7E8, 74x/76x ou 29 bits); nenhum e o B90 K-line
 * (motor 7A / UCH 26), que continua pela sequencia Renault KWP
 * e pelas definicoes DDT embutidas. O catalogo e usado para
 * registrar no diagnostico os perfis conhecidos e os comandos
 * de sessao 10C0/1003 aceitos nesses perfis.
 */
public final class RenaultCanProfiles {
    private RenaultCanProfiles() {}

    public static final String[][] PROFILES = {
            {"ABSESC_X_ALL_1003.db", "740", "760", "64", "10C0"},
            {"ABSESC_X_ALL_10C0.db", "740", "760", "64", "10C0"},
            {"APB_H45_P32M_V16.db", "755", "775", "64", "10C0"},
            {"A_IVI.db", "747", "767", "64", "1003"},
            {"A_IVI_Premium_Amplifier_v0.12__1.2.db", "782", "7A2", "64", "1003"},
            {"ClimBoxGen1__2.db", "744", "764", "64", "10C0"},
            {"ClimBoxGen3__4.db", "744", "764", "64", "1003"},
            {"Cluster_L1_L2_SW_ALL.db", "743", "763", "64", "1003"},
            {"CLUSTER_X52_X67_X79_X92_ALL.db", "743", "763", "64", "10C0"},
            {"CLUSTER_XBG_XBC_XBA_XBB_PY1B_X07_X98_X87_X82_XHA_XNN_ALL.db", "743", "763", "64", "10C0"},
            {"CMFB_CEPS_JTEKT_V3.2_20181030T122041.db", "742", "762", "64", "1003"},
            {"EMM2_T4_VS_SW_1__1_5.db", "74D", "76D", "64", "1003"},
            {"EMM2_T4_VS_SW_2_3_4_5.db", "74D", "76D", "64", "1003"},
            {"EMM_EDISON_SW_10.db", "74D", "76D", "64", "10C0"},
            {"EMM_EDISON_SW_11_12_13.db", "74D", "76D", "64", "10C0"},
            {"EMM_EDISON_SW_14_15.db", "74D", "76D", "64", "10C0"},
            {"H45_ph2_METER.db", "743", "763", "64", "10C0"},
            {"N_P32M_BCM_20100621_MHPark_forPh2.db", "745", "765", "64", "10C0"},
            {"PP_vesta.db", "743", "763", "64", "1003"},
            {"T4_VS_BCM_SW_ALL.db", "745", "765", "64", "10C0"},
            {"T4_VS_HFM_2.db", "799", "7B9", "64", "1003"},
            {"RenaultFapVer1", "7E0", "7E8", "64", "10C0"},
            {"RenaultFapVer2", "7E0", "7E8", "64", "10C0"},
            {"RenaultFapVer3", "7E0", "7E8", "64", "10C0"},
            {"EDC17C84_11_10C0.db", "7E0", "7E8", "64", "10C0"},
            {"EMS312X_11_10C0.db", "7E0", "7E8", "64", "10C0"},
            {"EMS3140_11_1003.db", "7E0", "7E8", "64", "1003"},
            {"EMS3140_29_1003.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"EMS3141_11.db", "7E0", "7E8", "64", "1003"},
            {"EMS3141_29.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"EMS3150_11.db", "7E0", "7E8", "64", "10C0"},
            {"EMS3155_11.db", "7E0", "7E8", "64", "10C0"},
            {"EMS3160_11.db", "7E0", "7E8", "64", "1003"},
            {"EMS3160_29.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"EMS3161_11.db", "7E0", "7E8", "64", "1003"},
            {"EMS3161_29.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"EMS316x_11.db", "7E0", "7E8", "64", "1003"},
            {"EMS316x_29.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"MD1CS006_11.db", "7E0", "7E8", "64", "1003"},
            {"MD1CS006_29.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"MD1CS016_11.db", "7E0", "7E8", "64", "1003"},
            {"MD1CS016_29.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"MDG1_7A00_11.db", "7E0", "7E8", "64", "1003"},
            {"MDG1_7A00_29.db", "18DA15F1", "18DAF115", "64", "1003"},
            {"ME17_920_11.db", "7E0", "7E8", "64", "10C0"},
            {"ME17_923_11.db", "7E0", "7E8", "64", "10C0"},
            {"MEG17_920_11.db", "7E0", "7E8", "64", "10C0"},
            {"MG1CA_11.db", "7E0", "7E8", "64", "10C0"},
            {"N_PB1D_11.db", "7E0", "7E8", "64", "1003"},
            {"SID307_11.db", "7E0", "7E8", "64", "10C0"},
            {"SID309_11.db", "7E0", "7E8", "64", "1003"},
            {"SID310_11.db", "7E0", "7E8", "64", "1003"},
            {"SID321_11.db", "7E0", "7E8", "64", "1003"},
            {"V50_1.db", "7E0", "7E8", "64", "10C0"},
    };

    public static int count() {
        return PROFILES.length;
    }

    /** Comandos de sessao distintos dos perfis (10C0 e 1003). */
    public static String[] startCommands() {
        java.util.LinkedHashSet<String> out =
                new java.util.LinkedHashSet<>();
        for (String[] p : PROFILES) out.add(p[4]);
        return out.toArray(new String[0]);
    }

    public static String describe() {
        return PROFILES.length + " perfis CAN Renault (ATST64, "
                + "sessao " + String.join("/", startCommands())
                + "); nenhum B90 K-line";
    }
}
