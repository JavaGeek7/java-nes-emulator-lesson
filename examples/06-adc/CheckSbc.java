public class CheckSbc {
    private static void check(int start, int operand, boolean carry, int a, int flags) {
        FirstCpu cpu = new FirstCpu();
        byte[] program = carry
                ? new byte[] {0x38, (byte) 0xA9, (byte) start, (byte) 0xE9, (byte) operand, 0}
                : new byte[] {(byte) 0xA9, (byte) start, (byte) 0xE9, (byte) operand, 0};
        cpu.loadAndRun(program);
        if (cpu.getA() != a || cpu.getStatus() != flags || cpu.getPc() != 0x8000 + program.length) {
            throw new AssertionError(String.format("SBC %02X - %02X: A=%02X P=%02X PC=%04X",
                    start, operand, cpu.getA(), cpu.getStatus(), cpu.getPc()));
        }
    }

    private static void checkMode(int opcode, int address, int... operand) {
        byte[] program = new byte[operand.length + 3];
        program[0] = 0x38;
        program[1] = (byte) opcode;
        for (int i = 0; i < operand.length; i++) {
            program[i + 2] = (byte) operand[i];
        }
        FirstCpu cpu = new FirstCpu();
        cpu.load(program);
        cpu.reset();
        cpu.setA(0x20);
        cpu.setX(1);
        cpu.setY(2);
        cpu.writeByte(0x00FF, 0xFE);
        cpu.writeByte(0x0000, 0x03);
        cpu.writeByte(address, 3);
        cpu.run();
        if (cpu.getA() != 0x1D || cpu.getStatus() != 1 || cpu.getPc() != 0x8000 + program.length) {
            throw new AssertionError(String.format("SBC opcode %02X", opcode));
        }
    }

    public static void main(String[] args) {
        check(5, 3, true, 2, 1);
        check(5, 3, false, 1, 1);
        check(0, 1, true, 0xFF, 0x80);
        check(3, 3, true, 0, 3);
        check(0x80, 1, true, 0x7F, 0x41);
        checkMode(0xE5, 0x10, 0x10);
        checkMode(0xF5, 0, 0xFF);
        checkMode(0xED, 0x03FF, 0xFF, 3);
        checkMode(0xFD, 0x0400, 0xFF, 3);
        checkMode(0xF9, 0x0401, 0xFF, 3);
        checkMode(0xE1, 0x03FE, 0xFE);
        checkMode(0xF1, 0x0400, 0xFF);
        System.out.println("OK");
    }
}
