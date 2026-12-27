public class CheckStack {
    public static void main(String[] args) {
        FirstCpu cpu = new FirstCpu();
        cpu.loadAndRun(new byte[] {0x38, 0x08, (byte) 0xA9, 0, 0x28, 0});
        if (cpu.readByte(0x01FD) != 0x31 || cpu.getStatus() != 1 || cpu.getPc() != 0x8006) {
            throw new AssertionError("PHP / PLP");
        }
        cpu.writeByte(0x01FE, 0xB1);
        cpu.writeByte(0x01FF, 0x34);
        cpu.writeByte(0x0100, 0x82);
        cpu.writeByte(0x8234, 0xE8);
        cpu.loadAndRun(new byte[] {0x40});
        if (cpu.getPc() != 0x8236 || cpu.getX() != 1 || cpu.getStatus() != 1) {
            throw new AssertionError("RTI destination");
        }
        System.out.println("OK");
    }
}
