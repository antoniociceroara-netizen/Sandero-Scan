package br.com.antonio.sanderoatuadores;

/**
 * Decisão pura (testável na JVM) do botão "Escolher conector/adaptador".
 *
 * Regressão corrigida em 0.3.1: tocar no botão nunca pode "não fazer
 * nada". Cada estado vira uma tela/diálogo visível: lista de pareados,
 * pedido de permissão, explicação para ligar o Bluetooth ou para parear
 * o OBDII nas configurações. Só usa aparelhos já pareados; não pede
 * localização nem descoberta.
 */
public final class BluetoothChoiceState {
    public enum Action {
        SHOW_LIST,
        REQUEST_PERMISSION,
        ENABLE_BLUETOOTH,
        PAIR_FIRST,
        NO_HARDWARE
    }

    private BluetoothChoiceState() {}

    public static Action decide(boolean hasBluetoothHardware,
                                boolean hasConnectPermission,
                                boolean bluetoothEnabled,
                                int bondedCount) {
        if (!hasBluetoothHardware) return Action.NO_HARDWARE;
        if (!hasConnectPermission) return Action.REQUEST_PERMISSION;
        if (bondedCount > 0) return Action.SHOW_LIST;
        if (!bluetoothEnabled) return Action.ENABLE_BLUETOOTH;
        return Action.PAIR_FIRST;
    }
}
