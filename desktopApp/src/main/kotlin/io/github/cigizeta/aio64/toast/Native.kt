package io.github.cigizeta.aio64.toast

import java.lang.foreign.AddressLayout
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemoryLayout
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle
import java.nio.charset.StandardCharsets

// Thin helpers over Java's foreign-function API (java.lang.foreign), so Aio64 can call Windows
// without a binding library (as Alfiere does). Everything here is 64-bit Windows only.

internal val linker: Linker = Linker.nativeLinker()

internal val PTR: AddressLayout = ValueLayout.ADDRESS
internal val INT: ValueLayout.OfInt = ValueLayout.JAVA_INT

/** A WinRT boolean: one byte, 0 or 1. */
internal val BYTE: ValueLayout.OfByte = ValueLayout.JAVA_BYTE

internal class WinError(what: String, code: Int) :
    RuntimeException("$what failed: 0x%08X".format(code))

/** Throws when an HRESULT reports failure (negative) or a Win32 status is not ERROR_SUCCESS. */
internal fun check(what: String, code: Int, hresult: Boolean = true) {
    if (if (hresult) code < 0 else code != 0) throw WinError(what, code)
}

internal fun library(name: String): SymbolLookup = SymbolLookup.libraryLookup(name, Arena.global())

internal fun SymbolLookup.function(name: String, result: MemoryLayout?, vararg args: MemoryLayout): MethodHandle {
    val symbol = find(name).orElseThrow { IllegalStateException("$name not found") }
    val descriptor =
        if (result == null) FunctionDescriptor.ofVoid(*args) else FunctionDescriptor.of(result, *args)
    return linker.downcallHandle(symbol, descriptor)
}

/** A NUL-terminated UTF-16 string, as Windows' W functions expect. */
internal fun Arena.wide(text: String): MemorySegment = allocateFrom(text, StandardCharsets.UTF_16LE)

/** A GUID in memory, from its usual "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx" form. */
internal fun Arena.guid(text: String): MemorySegment {
    val hex = text.replace("-", "")
    val segment = allocate(16)
    segment.set(ValueLayout.JAVA_INT_UNALIGNED, 0, hex.substring(0, 8).toLong(16).toInt())
    segment.set(ValueLayout.JAVA_SHORT_UNALIGNED, 4, hex.substring(8, 12).toInt(16).toShort())
    segment.set(ValueLayout.JAVA_SHORT_UNALIGNED, 6, hex.substring(12, 16).toInt(16).toShort())
    for (i in 0 until 8) {
        segment.set(ValueLayout.JAVA_BYTE, 8L + i, hex.substring(16 + 2 * i, 18 + 2 * i).toInt(16).toByte())
    }
    return segment
}

/** Reads the pointer an out-parameter received. */
internal fun MemorySegment.pointer(): MemorySegment = get(PTR, 0)

/**
 * Calls method [index] of the COM/WinRT object [self] through its vtable. Every such method
 * returns an HRESULT and takes the object itself first.
 */
internal fun comCall(self: MemorySegment, index: Int, what: String, vararg args: Pair<MemoryLayout, Any>) {
    val vtable = self.reinterpret(PTR.byteSize()).get(PTR, 0)
    val method = vtable.reinterpret((index + 1) * PTR.byteSize()).getAtIndex(PTR, index.toLong())
    val layouts = arrayOf<MemoryLayout>(PTR) + args.map { it.first }
    val handle = linker.downcallHandle(method, FunctionDescriptor.of(INT, *layouts))
    val result = handle.invokeWithArguments(listOf(self) + args.map { it.second }) as Int
    check(what, result)
}

/** IUnknown::Release, vtable slot 2. */
internal fun release(self: MemorySegment) {
    if (self == MemorySegment.NULL) return
    val vtable = self.reinterpret(PTR.byteSize()).get(PTR, 0)
    val method = vtable.reinterpret(3 * PTR.byteSize()).getAtIndex(PTR, 2)
    linker.downcallHandle(method, FunctionDescriptor.of(INT, PTR)).invokeWithArguments(self)
}
