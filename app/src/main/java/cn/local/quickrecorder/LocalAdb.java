package cn.local.quickrecorder;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.io.IOException;
import java.net.Socket;
import java.security.*;
import java.security.cert.Certificate;
import java.util.concurrent.TimeUnit;
import javax.security.auth.x500.X500Principal;

import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;

/** Only two operations are exposed: local pairing and starting our fixed key reader. */
final class LocalAdb {
    static final String DEVICE_NAME = "TapRec@Android";
    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "quick-recorder-local-adb-v1";

    private static final class Client extends AbsAdbConnectionManager {
        private final KeyStore.PrivateKeyEntry identity;

        Client(boolean create) throws Exception {
            KeyStore store = KeyStore.getInstance(KEYSTORE);
            store.load(null);
            if (!store.containsAlias(ALIAS)) {
                if (!create) throw new KeyStoreException("Pair again");
                KeyPairGenerator generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE);
                generator.initialize(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                        .setKeySize(2048)
                        .setCertificateSubject(new X500Principal("CN=TapRec"))
                        .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384,
                                KeyProperties.DIGEST_SHA512, KeyProperties.DIGEST_NONE)
                        .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PSS,
                                KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build());
                generator.generateKeyPair();
            }
            identity = (KeyStore.PrivateKeyEntry)store.getEntry(ALIAS, null);
            if (identity == null) throw new KeyStoreException("Missing local identity");
            setApi(Build.VERSION.SDK_INT);
            setHostAddress(RelayProtocol.LOCAL);
            setTimeout(6, TimeUnit.SECONDS);
            setThrowOnUnauthorised(true);
        }
        @Override protected PrivateKey getPrivateKey() { return identity.getPrivateKey(); }
        @Override protected Certificate getCertificate() { return identity.getCertificate(); }
        @Override protected String getDeviceName() { return DEVICE_NAME; }
    }

    static void pair(int port, String code) throws Exception {
        if (!PairingInput.portValid(port) || !PairingInput.codeValid(code))
            throw new IllegalArgumentException("Invalid pairing details");
        if (!new Client(true).pair(RelayProtocol.LOCAL, port, code))
            throw new IOException("Pairing failed");
    }

    static String readerCommand(String source) {
        if (source == null || !source.matches("/data/app/[a-zA-Z0-9_~=.\\-/]+/base\\.apk")
                || source.contains("..")) throw new IllegalArgumentException("Unexpected APK path");
        return "exec:CLASSPATH='" + source + "' /system/bin/setsid /system/bin/app_process "
                + "/system/bin cn.local.quickrecorder.VolumeDownReader </dev/null 2>/dev/null & wait";
    }

    static Socket activate(int port, String apk) throws Exception {
        if (!PairingInput.portValid(port)) throw new IllegalArgumentException("Invalid port");
        String command = readerCommand(apk);
        Client client = new Client(false);
        Socket peer = null;
        try {
            if (!client.connect(RelayProtocol.LOCAL, port)) throw new IOException("Connection timed out");
            if (Thread.interrupted()) throw new InterruptedException();
            try (AdbStream start = client.openStream(command)) {
                peer = RelayProtocol.connect(start.openInputStream());
            }
            return peer;
        } catch (Exception e) {
            if (peer != null) peer.close();
            throw e;
        } finally {
            // The paired ADB transport isn't needed while listening to the volume key.
            try { client.disconnect(); } catch (IOException ignored) { }
        }
    }
}
