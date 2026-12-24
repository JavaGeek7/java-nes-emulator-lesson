public class FirstCpu {
    int a;
    int x;
    int pc;
    int status;

    void run(byte[] program) {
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

    void loadA(int value) {
        a = value;
        updateFlags(a);
    }

    void transferAtoX() {
        x = a;
        updateFlags(x);
    }

    void incrementX() {
        x = (x + 1) & 0xFF;
        updateFlags(x);
    }

    void updateFlags(int value) {
        status &= ~(0x02 | 0x80);
        if (value == 0) {
            status |= 0x02;
        }
        if ((value & 0x80) != 0) {
            status |= 0x80;
        }
    }
}
