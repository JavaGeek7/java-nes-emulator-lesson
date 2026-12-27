public class CheckFlow {
    private static void check(int expectedX, int expectedPc, int... program) {
        byte[] bytes = new byte[program.length];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) program[i];
        }
        FirstCpu cpu = new FirstCpu();
        cpu.loadAndRun(bytes);
        if (cpu.getX() != expectedX || cpu.getPc() != expectedPc) {
            throw new AssertionError(String.format("X=%02X PC=%04X", cpu.getX(), cpu.getPc()));
        }
    }

    public static void main(String[] args) {
        check(0, 0x8006, 0xA9, 1, 0xD0, 1, 0xE8, 0);
        check(1, 0x8006, 0xA9, 0, 0xD0, 1, 0xE8, 0);
        check(0, 0x8007, 0xA9, 0xFE, 0xAA, 0xE8, 0xD0, 0xFD, 0);
        check(1, 0x8006, 0x4C, 4, 0x80, 0, 0xE8, 0);
        System.out.println("OK");
    }
}
