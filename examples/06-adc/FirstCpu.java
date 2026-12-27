import java.util.Map;

public class FirstCpu {
    private int a;
    private int x;
    private int pc;
    private int status;
    private int sp;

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

    public void setY(int value) {
        requireByteValue(value);
        y = value;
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


    private static final int PROGRAM_START = 0x8000;
    private final byte[] memory = new byte[0x10000];

    public int readByte(int address) {
        return Byte.toUnsignedInt(memory[address]);
    }

    public void writeByte(int address, int value) {
        requireByteValue(value);
        memory[address] = (byte) value;
    }


    private static final int RESET_VECTOR = 0xFFFC;

    private int readAddress(int address) {
        int low = readByte(address);
        int high = readByte((address + 1) & 0xFFFF);
        return (high << 8) | low;
    }

    private void writeAddress(int address, int value) {
        writeByte(address, value & 0xFF);
        writeByte((address + 1) & 0xFFFF, (value >>> 8) & 0xFF);
    }

    public void load(byte[] program) {
        if (program.length > RESET_VECTOR - PROGRAM_START) {
            throw new IllegalArgumentException("Program overlaps the reset vector");
        }
        System.arraycopy(program, 0, memory, PROGRAM_START, program.length);
        writeAddress(RESET_VECTOR, PROGRAM_START);
    }

    public void reset() {
        a = 0;
        x = 0;
        y = 0;
        status = 0;
        sp = 0xFD;
        pc = readAddress(RESET_VECTOR);
    }

    public void loadAndRun(byte[] program) {
        load(program);
        reset();
        run();
    }

    private int nextByte() {
        int value = readByte(pc);
        pc = (pc + 1) & 0xFFFF;
        return value;
    }


    private int y;

    private enum Mode {
        IMMEDIATE, ZERO_PAGE, ZERO_PAGE_X, ZERO_PAGE_Y,
        ABSOLUTE, ABSOLUTE_X, ABSOLUTE_Y, INDIRECT_X, INDIRECT_Y
    }

    private int readZeroPageAddress(int address) {
        int low = readByte(address);
        int high = readByte((address + 1) & 0xFF);
        return (high << 8) | low;
    }

    private int operandAddress(Mode mode) {
        return switch (mode) {
            case IMMEDIATE -> pc;
            case ZERO_PAGE -> readByte(pc);
            case ZERO_PAGE_X -> (readByte(pc) + x) & 0xFF;
            case ZERO_PAGE_Y -> (readByte(pc) + y) & 0xFF;
            case ABSOLUTE -> readAddress(pc);
            case ABSOLUTE_X -> (readAddress(pc) + x) & 0xFFFF;
            case ABSOLUTE_Y -> (readAddress(pc) + y) & 0xFFFF;
            case INDIRECT_X -> readZeroPageAddress((readByte(pc) + x) & 0xFF);
            case INDIRECT_Y -> (readZeroPageAddress(readByte(pc)) + y) & 0xFFFF;
        };
    }

    private void lda(Mode mode) {
        loadA(readByte(operandAddress(mode)));
    }

    private void sta(Mode mode) {
        writeByte(operandAddress(mode), a);
    }

    private void push(int value) {
        writeByte(0x0100 | sp, value);
        sp = (sp - 1) & 0xFF;
    }

    private int pop() {
        sp = (sp + 1) & 0xFF;
        return readByte(0x0100 | sp);
    }

    private void pullStatus() {
        status = pop() & ~0x30;
    }

    public void run() {
        while (true) {
            int opcode = nextByte();
            switch (opcode) {
                case 0x38 -> status |= C_MASK;
                case 0x08 -> push(status | 0x30);
                case 0x28 -> pullStatus();
                case 0x40 -> {
                    pullStatus();
                    int low = pop();
                    int high = pop();
                    pc = (high << 8) | low;
                }
                case 0xD0 -> {
                    int offset = (byte) nextByte();
                    if ((status & 0x02) == 0) {
                        pc = (pc + offset) & 0xFFFF;
                    }
                }
                case 0x4C -> pc = readAddress(pc);
                case 0xAA -> transferAtoX();
                case 0xE8 -> incrementX();
                case 0x00 -> {
                    return;
                }
                default -> executeMemoryInstruction(opcode);
            }
        }
    }

    private enum Action { LDA, STA, ADC, SBC }

    private record Instruction(Action action, Mode mode, int length) {}

    private static final Map<Integer, Instruction> MEMORY_OPS = Map.ofEntries(
            Map.entry(0x69, new Instruction(Action.ADC, Mode.IMMEDIATE, 2)),
            Map.entry(0x65, new Instruction(Action.ADC, Mode.ZERO_PAGE, 2)),
            Map.entry(0x75, new Instruction(Action.ADC, Mode.ZERO_PAGE_X, 2)),
            Map.entry(0x6D, new Instruction(Action.ADC, Mode.ABSOLUTE, 3)),
            Map.entry(0x7D, new Instruction(Action.ADC, Mode.ABSOLUTE_X, 3)),
            Map.entry(0x79, new Instruction(Action.ADC, Mode.ABSOLUTE_Y, 3)),
            Map.entry(0x61, new Instruction(Action.ADC, Mode.INDIRECT_X, 2)),
            Map.entry(0x71, new Instruction(Action.ADC, Mode.INDIRECT_Y, 2)),
            Map.entry(0xE9, new Instruction(Action.SBC, Mode.IMMEDIATE, 2)),
            Map.entry(0xE5, new Instruction(Action.SBC, Mode.ZERO_PAGE, 2)),
            Map.entry(0xF5, new Instruction(Action.SBC, Mode.ZERO_PAGE_X, 2)),
            Map.entry(0xED, new Instruction(Action.SBC, Mode.ABSOLUTE, 3)),
            Map.entry(0xFD, new Instruction(Action.SBC, Mode.ABSOLUTE_X, 3)),
            Map.entry(0xF9, new Instruction(Action.SBC, Mode.ABSOLUTE_Y, 3)),
            Map.entry(0xE1, new Instruction(Action.SBC, Mode.INDIRECT_X, 2)),
            Map.entry(0xF1, new Instruction(Action.SBC, Mode.INDIRECT_Y, 2)),
            Map.entry(0xA9, new Instruction(Action.LDA, Mode.IMMEDIATE, 2)),
            Map.entry(0xA5, new Instruction(Action.LDA, Mode.ZERO_PAGE, 2)),
            Map.entry(0xB5, new Instruction(Action.LDA, Mode.ZERO_PAGE_X, 2)),
            Map.entry(0xAD, new Instruction(Action.LDA, Mode.ABSOLUTE, 3)),
            Map.entry(0xBD, new Instruction(Action.LDA, Mode.ABSOLUTE_X, 3)),
            Map.entry(0xB9, new Instruction(Action.LDA, Mode.ABSOLUTE_Y, 3)),
            Map.entry(0xA1, new Instruction(Action.LDA, Mode.INDIRECT_X, 2)),
            Map.entry(0xB1, new Instruction(Action.LDA, Mode.INDIRECT_Y, 2)),
            Map.entry(0x85, new Instruction(Action.STA, Mode.ZERO_PAGE, 2)),
            Map.entry(0x95, new Instruction(Action.STA, Mode.ZERO_PAGE_X, 2)),
            Map.entry(0x8D, new Instruction(Action.STA, Mode.ABSOLUTE, 3)),
            Map.entry(0x9D, new Instruction(Action.STA, Mode.ABSOLUTE_X, 3)),
            Map.entry(0x99, new Instruction(Action.STA, Mode.ABSOLUTE_Y, 3)),
            Map.entry(0x81, new Instruction(Action.STA, Mode.INDIRECT_X, 2)),
            Map.entry(0x91, new Instruction(Action.STA, Mode.INDIRECT_Y, 2))
    );

    private void executeMemoryInstruction(int opcode) {
        Instruction instruction = MEMORY_OPS.get(opcode);
        if (instruction == null) {
            throw new IllegalArgumentException("Unknown opcode: " + opcode);
        }

        switch (instruction.action()) {
            case LDA -> lda(instruction.mode());
            case STA -> sta(instruction.mode());
            case ADC -> addWithCarry(readByte(operandAddress(instruction.mode())));
            case SBC -> addWithCarry(readByte(operandAddress(instruction.mode())) ^ 0xFF);
        }
        pc = (pc + instruction.length() - 1) & 0xFFFF;
    }

    private static final int C_MASK = 0x01;
    private static final int V_MASK = 0x40;

    private void addWithCarry(int value) {
        int carryIn = status & C_MASK;
        int sum = a + value + carryIn;
        int signedSum = (byte) a + (byte) value + carryIn;

        status &= ~(C_MASK | V_MASK);
        if (sum > 0xFF) {
            status |= C_MASK;
        }
        if (signedSum < -128 || signedSum > 127) {
            status |= V_MASK;
        }
        loadA(sum & 0xFF);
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
