public class CheckAdcModes {
    private static void check(int address, int x, int y, int... program) {
        byte[] code = new byte[program.length];
        for (int i = 0; i < program.length; i++) {
            code[i] = (byte) program[i];
        }
        FirstCpu cpu = new FirstCpu();
        cpu.load(code);
        cpu.reset();
        cpu.setA(0x12);
        cpu.setX(x);
        cpu.setY(y);
        cpu.writeByte(0x00FF, 0xFF);
        cpu.writeByte(0x0000, 0x03);
        cpu.writeByte(0x03FF, 0x05);
        cpu.writeByte(0x0400, 0x09);
        if (address != 0x03FF && address != 0x0400) {
            cpu.writeByte(address, 0x05);
        }
        cpu.run();
        if (cpu.getA() != (address == 0x0400 ? 0x1B : 0x17) || cpu.getStatus() != 0
                || cpu.getPc() != 0x8000 + code.length) {
            throw new AssertionError(String.format("opcode %02X: A=%02X P=%02X PC=%04X",
                    program[0], cpu.getA(), cpu.getStatus(), cpu.getPc()));
        }
    }

    public static void main(String[] args) {
        check(0x0010, 1, 2, 0x65, 0x10, 0x00);
        check(0x0000, 1, 2, 0x75, 0xFF, 0x00);
        check(0x0300, 1, 2, 0x6D, 0x00, 0x03, 0x00);
        check(0x0400, 1, 2, 0x7D, 0xFF, 0x03, 0x00);
        check(0x0400, 2, 1, 0x79, 0xFF, 0x03, 0x00);
        check(0x03FF, 1, 2, 0x61, 0xFE, 0x00);
        check(0x0400, 2, 1, 0x71, 0xFF, 0x00);
        FirstCpu cpu = new FirstCpu();
        cpu.writeByte(0x0400, 0x03);
        cpu.loadAndRun(new byte[] {(byte) 0xA9, 0x01, (byte) 0xAA,
                0x7D, (byte) 0xFF, 0x03, 0x00});
        if (cpu.getA() != 4 || cpu.getStatus() != 0 || cpu.getPc() != 0x8007) {
            throw new AssertionError("ADC absolute X crosses page");
        }
        System.out.println("OK");
    }
}
