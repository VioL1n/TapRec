package cn.local.quickrecorder;

/** No addresses or shell text can be entered. Distinguish pairing and connection ports. */
final class PairingInput {
    final int port;
    final String code;

    private PairingInput(int port, String code) { this.port = port; this.code = code; }

    static boolean portValid(int port) { return port >= 1024 && port <= 65535; }
    static boolean codeValid(String code) { return code != null && code.matches("[0-9]{6}"); }
    static int parsePort(String text) {
        if (text == null || !text.matches("[0-9]{4,5}")) return 0;
        int value = Integer.parseInt(text);
        return portValid(value) ? value : 0;
    }

    static PairingInput parse(CharSequence value, int discoveredPort) {
        if (value == null || value.length() > 32) return null;
        String[] fields = value.toString().trim().split("[\\s:：,，]+");
        if (fields.length > 2) return null;
        int port = fields.length == 2 ? parsePort(fields[0]) : discoveredPort;
        String code = fields[fields.length - 1];
        return portValid(port) && codeValid(code) ? new PairingInput(port, code) : null;
    }
}
