package br.com.antonio.sanderoatuadores;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Mantem o processo e o socket SPP vivos quando a tela sai de
 * primeiro plano. O socket continua sendo o mesmo objeto usado
 * pela MainActivity; voltar ao aplicativo nao reconecta.
 */
public final class BackgroundConnectionService extends Service {
    public static final String ACTION_START =
            "br.com.antonio.sanderoatuadores.START_BACKGROUND_CONNECTION";
    public static final String ACTION_DISCONNECT =
            "br.com.antonio.sanderoatuadores.DISCONNECT_BACKGROUND_CONNECTION";

    private static final String CHANNEL_ID = "conexao-obd2";
    private static final int NOTIFICATION_ID = 3401;

    private static final AsyncLogBuffer LOG_BUFFER = new AsyncLogBuffer();
    private static final ExecutorService IO =
            Executors.newSingleThreadExecutor();
    private static Elm327Client elm;
    private static volatile boolean liveWanted;
    private static volatile boolean backgroundWanted;

    public static AsyncLogBuffer logBuffer() {
        return LOG_BUFFER;
    }

    public static ExecutorService io() {
        return IO;
    }

    public static synchronized Elm327Client elm(
            Elm327Client.Logger logger) {
        if (elm == null) {
            elm = new Elm327Client(logger);
        } else {
            elm.setLogger(logger);
        }
        return elm;
    }

    public static synchronized Elm327Client existingElm() {
        return elm;
    }

    public static boolean liveWanted() {
        return liveWanted;
    }

    public static void setLiveWanted(boolean wanted) {
        liveWanted = wanted;
    }

    public static void start(Context context) {
        backgroundWanted = true;
        Intent intent = new Intent(context,
                BackgroundConnectionService.class)
                .setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    public static void stop(Context context) {
        backgroundWanted = false;
        context.stopService(new Intent(context,
                BackgroundConnectionService.class));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_DISCONNECT.equals(action)) {
            backgroundWanted = false;
            liveWanted = false;
            Elm327Client client = existingElm();
            if (client != null) client.closeQuietly();
            LOG_BUFFER.log("Desconectado pela notificação.");
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        backgroundWanted = true;
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // Fechar/remover a tela nao encerra a conexao pedida:
        // stopWithTask=false e o servico ja esta em primeiro plano.
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification buildNotification() {
        NotificationManager manager = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Conexão OBD2",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(
                    "Mantém a conexão com o adaptador em segundo plano");
            manager.createNotificationChannel(channel);
        }

        Intent openIntent = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);

        Intent disconnectIntent = new Intent(this,
                BackgroundConnectionService.class)
                .setAction(ACTION_DISCONNECT);
        PendingIntent disconnectPending = PendingIntent.getService(
                this, 1, disconnectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("Sandero Scan conectado")
                .setContentText(
                        "Conexão mantida em segundo plano")
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                        "Desconectar", disconnectPending)
                .build();
    }
}
