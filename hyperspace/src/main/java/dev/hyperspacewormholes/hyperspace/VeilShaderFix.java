package dev.hyperspacewormholes.hyperspace;

import com.bawnorton.mixinsquared.api.MixinCanceller;
import java.io.*;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.slf4j.*;

// Skips an old Veil mixin that crashes with newer Sodium versions
public class VeilShaderFix implements MixinCanceller {
    private static final String VEIL_MIXIN = "foundry.veil.fabric.mixin.compat.sodium.ShaderLoaderMixin";
    private static final String GL_SHADER = "net/caffeinemc/mods/sodium/client/gl/shader/GlShader";
    private static final String STRING_END = "Ljava/lang/String;)V";
    // Hyperspace.LOGGER would load Minecraft classes before their mixins
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperspace_wormholes");
    private Boolean cancel;

    @Override
    public boolean shouldCancel(List<String> targetClassNames, String mixinClassName) {
        if (!VEIL_MIXIN.equals(mixinClassName)) return false;
        if (cancel == null) {
            cancel = veilWantsStringShader() && !sodiumHasStringShader();
            if (cancel) LOGGER.warn("Skipping Veil's Sodium ShaderLoaderMixin: this Veil (bundled with Effective) hooks a GlShader(String) "
                    + "constructor this Sodium doesn't have, and would crash the game when shaders are off");
        }
        return cancel;
    }

    private static boolean veilWantsStringShader() {
        return readMethods(VEIL_MIXIN.replace('.', '/')).stream()
                .anyMatch(method -> targetsStringShader(method.visibleAnnotations) || targetsStringShader(method.invisibleAnnotations));
    }

    private static boolean targetsStringShader(Object value) {
        if (value instanceof String text) return text.contains(GL_SHADER + ";<init>(") && text.endsWith(STRING_END);
        if (value instanceof AnnotationNode annotation) return targetsStringShader(annotation.values);
        return value instanceof List<?> list && list.stream().anyMatch(VeilShaderFix::targetsStringShader);
    }

    private static boolean sodiumHasStringShader() {
        List<MethodNode> methods = readMethods(GL_SHADER);
        return methods.isEmpty() || methods.stream().anyMatch(method -> method.name.equals("<init>") && method.desc.endsWith(STRING_END));
    }

    private static List<MethodNode> readMethods(String className) {
        try (InputStream in = VeilShaderFix.class.getClassLoader().getResourceAsStream(className + ".class")) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
            return node.methods;
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }
}
