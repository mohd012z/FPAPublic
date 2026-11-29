package fun.fpa;

/** Read-only header diagnostics; never executes input. */
public final class BinaryHeaderInspector {
    private BinaryHeaderInspector() {}
    public static String inspect(byte[] header, int count) {
        if (header == null || count < 0 || count > 64 || count > header.length) throw new IllegalArgumentException("Invalid header bounds");
        boolean elf = count >= 4 && header[0] == 127 && header[1] == 'E' && header[2] == 'L' && header[3] == 'F';
        String diagnostic = "ELF magic not detected.";
        if (elf) {
            if (count < 16) {
                diagnostic = "Rejected: truncated ELF identification.";
            } else {
                int cls = header[4] & 255;
                int data = header[5] & 255;
                int version = header[6] & 255;
                int minimum = cls == 1 ? 52 : 64;
                if ((cls != 1 && cls != 2) || (data != 1 && data != 2) || version != 1 || count < minimum) {
                    diagnostic = "Rejected: invalid or truncated ELF header.";
                } else {
                    java.nio.ByteBuffer buffer = java.nio.ByteBuffer.wrap(header).order(data == 1 ? java.nio.ByteOrder.LITTLE_ENDIAN : java.nio.ByteOrder.BIG_ENDIAN);
                    int machine = buffer.getShort(18) & 65535;
                    int size = buffer.getShort(cls == 1 ? 40 : 52) & 65535;
                    if (size != minimum || buffer.getInt(20) != 1) {
                        diagnostic = "Rejected: inconsistent ELF header.";
                    } else {
                        diagnostic = "ELF" + (cls == 1 ? "32" : "64") + ", machine " + machine + ", " + (data == 1 ? "little endian" : "big endian") + ". Header checks passed; sections and segments not validated.";
                    }
                }
            }
        }
        return diagnostic;
    }
}
