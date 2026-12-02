package io.github.asmflow.assembly.armv7.emulator


class ARMv7RegisterState {
    private val registerFile = IntArray(16)
    private val cpsr = ARMv7CPSR()

    /**
     * Whether PC has been written since the last [clearPCWritten]. The emulator uses this to tell a
     * taken branch apart from sequential execution, since a branch can land on any address.
     */
    var pcWritten = false
        private set

    fun reset() {
        registerFile.fill(0)
        cpsr.N = false
        cpsr.Z = false
        cpsr.C = false
        cpsr.V = false
        pcWritten = false
    }

    fun copyRegistersInto(destination: IntArray) {
        registerFile.copyInto(destination)
    }

    fun clearPCWritten() {
        pcWritten = false
    }

    fun set(id: Int, value: Int) {
        if (id < 0 || id >= registerFile.size) throw EmulationException("Invalid register id: $id")
        registerFile[id] = value
        if (id == 15) pcWritten = true
    }

    fun get(id: Int): Int {
        if (id < 0 || id >= registerFile.size) throw EmulationException("Invalid register id: $id")
        return registerFile[id]
    }

    fun getSP(): Int = get(13)
    fun setSP(value: Int) = set(13, value)

    fun getLR(): Int = get(14)
    fun setLR(value: Int) = set(14, value)

    fun getPC(): Int = get(15)
    fun setPC(value: Int) = set(15, value)
    fun incrementPC() = setPC(getPC() + 4)

    fun getCPSR(): ARMv7CPSR = cpsr
}
