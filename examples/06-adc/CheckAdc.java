public class CheckAdc {
    private static void expect(String label, int a, int p, int pc, FirstCpu cpu) {
        if (cpu.getA() != a || cpu.getStatus() != p || cpu.getPc() != pc) {
            throw new AssertionError(String.format("%s: A=%02X P=%02X PC=%04X",
                    label, cpu.getA(), cpu.getStatus(), cpu.getPc()));
        }
    }

    private static void check(String label, int a, int p, int pc, int... program) {
        byte[] bytes = new byte[program.length];
        for (int i = 0; i < program.length; i++) {
            bytes[i] = (byte) program[i];
        }
        FirstCpu cpu = new FirstCpu();
        cpu.loadAndRun(bytes);
        expect(label, a, p, pc, cpu);
    }

    public static void main(String[] args) {
        check("ordinary", 0x15, 0x00, 0x8005, 0xA9, 0x12, 0x69, 0x03, 0x00);
        check("V only among C and V", 0x80, 0xC0, 0x8005, 0xA9, 0x7F, 0x69, 0x01, 0x00);
        check("C and Z", 0x00, 0x03, 0x8005, 0xA9, 0xFF, 0x69, 0x01, 0x00);
        check("carry input", 0x03, 0x00, 0x8007, 0xA9, 0xFF, 0x69, 0x01, 0x69, 0x02, 0x00);
        check("clear V and N", 0x05, 0x00, 0x8009, 0xA9, 0x7F, 0x69, 0x01, 0xA9, 0x03, 0x69, 0x02, 0x00);
        check("negative overflow", 0x7F, 0x41, 0x8005, 0xA9, 0x80, 0x69, 0xFF, 0x00);
        System.out.println("OK");
    }
}
