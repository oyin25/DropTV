package dev.droptv;

import android.app.Application;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w390dp-h820dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MainActivityTest {
    private ActivityController<MainActivity> activity;
    private ServiceController<TransferService> service;
    private MainActivity screen;

    @Before public void showScreen() {
        Application app = RuntimeEnvironment.getApplication();
        service = Robolectric.buildService(TransferService.class).create();
        shadowOf(app).setComponentNameAndServiceForBindService(
                new ComponentName(app, TransferService.class), service.get().onBind(new Intent()));
        activity = Robolectric.buildActivity(MainActivity.class).setup();
        screen = activity.get();
        idle();
    }

    @After public void close() {
        if (activity != null) activity.pause().stop().destroy();
        if (service != null) service.destroy();
        TransferService.LOG.clear();
    }

    @Test public void homeValidatesIpAndPassesAddressToService() throws Exception {
        capture("home");
        // Robolectric queues the initial service binding alongside start requests.
        shadowOf(screen).clearStartedServices();
        EditText ip = screen.findViewById(R.id.ip);
        EditText port = screen.findViewById(R.id.port);
        assertEquals("5555", port.getText().toString());
        screen.findViewById(R.id.connect).performClick();
        assertTrue(text(R.id.result).contains("IP address"));
        ip.setText("192.168.1.56");
        screen.findViewById(R.id.connect).performClick();
        Intent request = shadowOf(screen).getNextStartedService();
        assertNotNull(request);
        assertEquals(TransferService.CONNECT, request.getAction());
        assertEquals("192.168.1.56", request.getStringExtra("ip"));
    }

    @Test public void commandsCanBeCopiedAndExported() throws Exception {
        screen.findViewById(R.id.logs_tab).performClick();
        idle();
        assertTrue(screen.findViewById(R.id.empty).isShown());
        assertFalse(screen.findViewById(R.id.copy).isEnabled());
        TransferService.LOG.add("$ adb connect 192.168.1.56:5555");
        TransferService.LOG.add("Waiting for approval on the TV");
        TransferService.LOG.add("$ adb shell getprop ro.product.model");
        TransferService.LOG.add("Living room TV");
        TransferService.LOG.add("Connected to Living room TV at 192.168.1.56:5555");
        service.get().listener.run();
        idle();
        assertTrue(text(R.id.log_text).contains("adb connect"));
        screen.findViewById(R.id.copy).performClick();
        assertEquals(TransferService.LOG.snapshot(), screen.getSystemService(ClipboardManager.class)
                .getPrimaryClip().getItemAt(0).getText().toString());
        capture("logs");
        screen.findViewById(R.id.export).performClick();
        Intent intent = shadowOf(screen).getNextStartedActivityForResult().intent;
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.getAction());
        assertEquals("text/plain", intent.getType());
        Uri uri = Uri.parse("content://local.test/logs.txt");
        CountDownLatch closed = new CountDownLatch(1);
        ByteArrayOutputStream sink = new ByteArrayOutputStream() {
            @Override public void close() { closed.countDown(); }
        };
        shadowOf(screen.getContentResolver()).registerOutputStream(uri, sink);
        screen.onActivityResult(LogPanel.EXPORT, android.app.Activity.RESULT_OK, new Intent().setData(uri));
        assertTrue(closed.await(3, TimeUnit.SECONDS));
        assertEquals(TransferService.LOG.snapshot(), sink.toString("UTF-8"));
        screen.findViewById(R.id.home_tab).performClick();
        assertTrue(screen.findViewById(R.id.home).isShown());
    }

    @Test public void foregroundWorkerReportsFailureAndRestoresControls() throws Exception {
        TransferService relay = service.get();
        Intent request = new Intent(screen, TransferService.class).setAction(TransferService.CONNECT)
                .putExtra("ip", "invalid").putExtra("port", "5555");
        relay.onStartCommand(request, 0, 1);
        assertTrue(relay.busy());
        assertEquals("Cancel", text(R.id.connect));
        assertFalse(screen.findViewById(R.id.send).isEnabled());
        for (int i = 0; relay.busy() && i < 100; i++) {
            Thread.sleep(10);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertFalse(relay.busy());
        assertTrue(relay.error);
        assertTrue(TransferService.LOG.snapshot().contains("IP address"));
        assertEquals("Connect", text(R.id.connect));
        assertTrue(screen.findViewById(R.id.send).isEnabled());
    }

    @Test public void connectedActionsOpenTheRightPickers() throws Exception {
        TransferService relay = service.get();
        relay.address = "192.168.1.56:5555";
        relay.model = "Living room TV";
        relay.listener.run();
        idle();
        capture("connected");
        assertEquals(View.GONE, screen.findViewById(R.id.fields).getVisibility());
        screen.findViewById(R.id.send).performClick();
        Intent files = shadowOf(screen).getNextStartedActivityForResult().intent;
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, files.getAction());
        assertTrue(files.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false));
        screen.findViewById(R.id.install).performClick();
        Intent app = shadowOf(screen).getNextStartedActivityForResult().intent;
        assertFalse(app.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, true));
        screen.findViewById(R.id.connect).performClick();
        assertFalse(relay.connected());
    }

    @Test @Config(qualifiers = "w320dp-h620dp-night-xhdpi")
    public void smallScreen() throws Exception {
        capture("compact");
        screen.findViewById(R.id.install).performClick();
        assertTrue(text(R.id.result).contains("Connect"));
        assertTrue(screen.findViewById(R.id.ip).hasFocus());
    }

    private void idle() {
        shadowOf(Looper.getMainLooper()).idleFor(350, TimeUnit.MILLISECONDS);
    }

    private String text(int id) {
        return ((TextView) screen.findViewById(id)).getText().toString();
    }

    private void capture(String name) throws Exception {
        String directory = System.getProperty("droptv.screenshots");
        if (directory == null) return;
        View view = screen.findViewById(R.id.root);
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(screen.getColor(R.color.canvas));
        view.draw(canvas);
        try (FileOutputStream file = new FileOutputStream(new File(directory, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, file);
        }
        bitmap.recycle();
    }
}
