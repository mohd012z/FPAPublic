package fun.fpa;
import org.junit.Test;
import static org.junit.Assert.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class BinaryHeaderInspectorTest {
    private byte[] elf(boolean wide, ByteOrder order) {
        byte[] b = new byte[wide ? 64 : 52];
        b[0]=127; b[1]='E'; b[2]='L'; b[3]='F';
        b[4]=(byte)(wide?2:1); b[5]=(byte)(order==ByteOrder.LITTLE_ENDIAN?1:2); b[6]=1;
        ByteBuffer v=ByteBuffer.wrap(b).order(order);
        v.putShort(18,(short)(wide?183:40)); v.putInt(20,1);
        v.putShort(wide?52:40,(short)b.length);
        return b;
    }
    @Test public void arm64() { byte[] b=elf(true,ByteOrder.LITTLE_ENDIAN); assertTrue(BinaryHeaderInspector.inspect(b,b.length).contains("machine 183")); }
    @Test public void bigEndian() { byte[] b=elf(false,ByteOrder.BIG_ENDIAN); assertTrue(BinaryHeaderInspector.inspect(b,b.length).contains("big endian")); }
    @Test public void truncated() { assertTrue(BinaryHeaderInspector.inspect(elf(true,ByteOrder.LITTLE_ENDIAN),20).startsWith("Rejected")); }
    @Test public void wrongVersion() { byte[] b=elf(true,ByteOrder.LITTLE_ENDIAN); b[6]=0; assertTrue(BinaryHeaderInspector.inspect(b,b.length).startsWith("Rejected")); }
    @Test(expected=IllegalArgumentException.class) public void oversized() { BinaryHeaderInspector.inspect(new byte[65],65); }
    @Test(expected=IllegalArgumentException.class) public void negative() { BinaryHeaderInspector.inspect(new byte[64],-1); }
    @Test(expected=IllegalArgumentException.class) public void nullInput() { BinaryHeaderInspector.inspect(null,0); }
    @Test public void empty() { assertEquals("ELF magic not detected.",BinaryHeaderInspector.inspect(new byte[0],0)); }
}
