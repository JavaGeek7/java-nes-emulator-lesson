public class FirstCpu {
    private int a;
    private int x;
    private int pc;
    private int status;

    public int getA() {
        return a;
    }

    public void setA(int value) {
        requireByteValue(value);
        a = value;
    }

    public int getX() {
        return x;
    }

    public void setX(int value) {
        requireByteValue(value);
        x = value;
    }

    public int getPc() {
        return pc;
    }

    public int getStatus() {
        return status;
    }

    private static void requireByteValue(int value) {
        if (value < 0 || value > 0xFF) {
            throw new IllegalArgumentException("Register value must be between 0 and 255");
        }
    }

    public void run(byte[] program) {
        pc = 0;
        while (true) {
            int opcode = Byte.toUnsignedInt(program[pc]);
            pc++;

            switch (opcode) {
                case 0xA9 -> {
                    int value = Byte.toUnsignedInt(program[pc]);
                    pc++;
                    loadA(value);
                }
                case 0xAA -> transferAtoX();
                case 0xE8 -> incrementX();
                case 0x00 -> {
                    return;
                }
                default -> throw new IllegalArgumentException(
                        "Unknown opcode: " + opcode);
            }
        }
    }

    private void loadA(int value) {
        a = value;
        updateFlags(a);
    }

    private void transferAtoX() {
        x = a;
        updateFlags(x);
    }

    private void incrementX() {
        x = (x + 1) & 0xFF;
        updateFlags(x);
    }

    private void updateFlags(int value) {
        status &= ~(0x02 | 0x80);
        if (value == 0) {
            status |= 0x02;
        }
        if ((value & 0x80) != 0) {
            status |= 0x80;
        }
    }
}
