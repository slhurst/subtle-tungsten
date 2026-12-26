package org.merrihurst.subtletungsten.engine;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The Rust port of the engine ({@code subtle-tungsten-native}), loaded for as long as the JVM runs, as whatever the app
 * uses it for lives that long anyway.
 */
public final class NativeLibrary {

    private final SymbolLookup symbols;

    /**
     * @param library the port's library, as {@code cargo build --release} makes it
     */
    public NativeLibrary(Path library) {
        if (!Files.isRegularFile(library)) {
            throw new IllegalArgumentException("The native library isn't there: " + library);
        }
        symbols = SymbolLookup.libraryLookup(library, Arena.global());
    }

    public MethodHandle function(String name, FunctionDescriptor type) {
        return Linker.nativeLinker().downcallHandle(symbols.find(name)
                .orElseThrow(() -> new IllegalStateException("The native library has no " + name)), type);
    }
}
