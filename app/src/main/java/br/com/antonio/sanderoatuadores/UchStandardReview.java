package br.com.antonio.sanderoatuadores;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Comparação somente com os modelos de escrita de fábrica da
 * definição UCH_transv. Não representa um "ideal" universal:
 * equipamentos e preferências continuam sujeitos à seleção manual.
 */
public final class UchStandardReview {
    private UchStandardReview() {}

    // Ecriture ConfiguUsine - Paramètres généraux: 3BD0 + 4 bytes.
    private static final byte[] FACTORY_CONFIG = {
            (byte) 0x80, (byte) 0xCA, 0x0C, 0x67
    };

    // Ecriture Configuration usine: 3BD1 + 56 bytes. Os índices
    // abaixo seguem as posições 1..58 do pedido/resposta 61D1.
    private static final byte[] FACTORY_PARAMETERS = {
            0x3B, (byte) 0xD1, 0x05, 0x00, 0x00, 0x24, 0x24, 0x26,
            0x00, 0x00, 0x18, 0x14, 0x0F, 0x02, 0x02, 0x00,
            0x00, 0x00, 0x00, 0x00, 0x01, 0x03, 0x29, 0x00,
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x03, 0x00,
            0x08, 0x32, 0x14, 0x02, 0x1E, 0x0A, 0x68, 0x0A,
            0x0E, 0x08, 0x00, 0x0A, 0x5C, 0x0A, 0x00, 0x04,
            0x08, 0x04
    };

    public static final class Item {
        public final String key;
        public final String title;
        public final String currentText;
        public final String standardText;
        public final boolean adjustable;
        public final UchCatalog.Config config;
        public final UchCatalog.Parameter parameter;
        public final boolean currentEnabled;
        public final boolean standardEnabled;
        public final int currentRaw;
        public final int standardRaw;

        private Item(UchCatalog.Config config, boolean current,
                     boolean standard) {
            this.key = "CONFIG:" + config.name();
            this.title = config.title;
            this.currentText = config.label(current);
            this.standardText = config.label(standard);
            this.adjustable = adjustable(config);
            this.config = config;
            this.parameter = null;
            this.currentEnabled = current;
            this.standardEnabled = standard;
            this.currentRaw = current ? 1 : 0;
            this.standardRaw = standard ? 1 : 0;
        }

        private Item(UchCatalog.Parameter parameter, int current,
                     int standard) {
            this.key = "PARAMETER:" + parameter.name();
            this.title = parameter.title;
            this.currentText = parameter.formatRaw(current);
            this.standardText = parameter.formatRaw(standard);
            this.adjustable = parameter.writable;
            this.config = null;
            this.parameter = parameter;
            this.currentEnabled = false;
            this.standardEnabled = false;
            this.currentRaw = current;
            this.standardRaw = standard;
        }

        public String describe() {
            return title + ": atual " + currentText
                    + " • padrão " + standardText;
        }
    }

    public static boolean factoryValue(UchCatalog.Config config) {
        int index = config.configByteIndex - 2;
        return index >= 0 && index < FACTORY_CONFIG.length
                && ((FACTORY_CONFIG[index] >> config.bit) & 1) == 1;
    }

    public static int factoryRaw(UchCatalog.Parameter parameter) {
        int index = parameter.firstByte - 1;
        return index >= 0 && index < FACTORY_PARAMETERS.length
                ? FACTORY_PARAMETERS[index] & 0xFF : -1;
    }

    /** Chave/RF e tipo físico do botão nunca entram no ajuste. */
    public static boolean adjustable(UchCatalog.Config config) {
        return config != UchCatalog.Config.LOCK_BUTTON_ONE_POSITION
                && config != UchCatalog.Config.RF_PRESENT
                && config != UchCatalog.Config.KEY_TWO_BUTTONS;
    }

    public static int comparableCount() {
        return UchCatalog.Config.values().length
                + UchCatalog.Parameter.values().length;
    }

    public static int adjustableCount() {
        int count = 0;
        for (UchCatalog.Config config : UchCatalog.Config.values()) {
            if (adjustable(config)) count++;
        }
        for (UchCatalog.Parameter parameter
                : UchCatalog.Parameter.values()) {
            if (parameter.writable) count++;
        }
        return count;
    }

    public static int nonAdjustableCount() {
        return comparableCount() - adjustableCount();
    }

    /** Retorna somente itens conhecidos e diferentes do padrão. */
    public static List<Item> differences(
            Map<String, Boolean> configValues,
            Map<String, Integer> parameterValues) {
        List<Item> result = new ArrayList<>();
        if (configValues != null) {
            for (UchCatalog.Config config : UchCatalog.Config.values()) {
                Boolean current = configValues.get(config.name());
                if (current == null) continue;
                boolean standard = factoryValue(config);
                if (current.booleanValue() != standard) {
                    result.add(new Item(config, current, standard));
                }
            }
        }
        if (parameterValues != null) {
            for (UchCatalog.Parameter parameter
                    : UchCatalog.Parameter.values()) {
                Integer current = parameterValues.get(parameter.name());
                int standard = factoryRaw(parameter);
                if (current == null || standard < 0) continue;
                if (current.intValue() != standard) {
                    result.add(new Item(parameter, current, standard));
                }
            }
        }
        return result;
    }
}
