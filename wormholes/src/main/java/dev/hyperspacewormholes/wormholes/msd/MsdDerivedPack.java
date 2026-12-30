package dev.hyperspacewormholes.wormholes.msd;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.*;

public final class MsdDerivedPack implements PackResources {
    private static final Logger LOGGER = LoggerFactory.getLogger("hyperspace_wormholes");
    private static final Set<String> LOGGED_PIECES = ConcurrentHashMap.newKeySet();

    private final PackLocationInfo info = new PackLocationInfo("hyperspace_wormholes_msd", Component.literal("H&W Mega Showdown builds"),
            PackSource.BUILT_IN, Optional.empty());
    private final List<PackResources> lowerPacks;
    private final Map<PackType, Map<String, IoSupplier<InputStream>>> files = new EnumMap<>(PackType.class);

    private MsdDerivedPack(List<PackResources> lowerPacks) {
        this.lowerPacks = lowerPacks;
    }

    public static List<PackResources> addAbove(List<PackResources> packs) {
        if (packs.isEmpty() || packs.stream().anyMatch(MsdDerivedPack.class::isInstance)) return packs;
        List<PackResources> all = new ArrayList<>(packs);
        all.add(new MsdDerivedPack(List.copyOf(packs)));
        return all;
    }

    private synchronized Map<String, IoSupplier<InputStream>> getFiles(PackType type) {
        return files.computeIfAbsent(type, this::load);
    }

    private Map<String, IoSupplier<InputStream>> load(PackType type) {
        Map<String, IoSupplier<InputStream>> built = new HashMap<>();
        try {
            for (MsdTransforms.Piece piece : MsdTransforms.getPieces()) {
                if (piece.outputs().getFirst().path().startsWith(type.getDirectory() + "/")) addPiece(type, piece, built);
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Couldn't read H&W's Mega Showdown patches", e);
        }
        return built;
    }

    // These files need each other. If one is missing none of them get used
    private void addPiece(PackType type, MsdTransforms.Piece piece, Map<String, IoSupplier<InputStream>> built) {
        Map<String, byte[]> sources = new HashMap<>();
        for (MsdTransforms.Output output : piece.outputs()) {
            byte[] source = sources.computeIfAbsent(output.source(), path -> readSource(type, path));
            if (MsdTransforms.isUnchanged(source, output)) continue;

            String problem = source == null ? "is missing" : "has changed";
            if (LOGGED_PIECES.add(piece.name())) LOGGER.warn("{} {}, so H&W is skipping {}", output.source(), problem, piece.name());
            if (piece.skipFile() != null) built.put(piece.skipFile(), () -> new ByteArrayInputStream(MsdTransforms.getSkipFile(piece)));
            return;
        }
        for (MsdTransforms.Output output : piece.outputs()) {
            built.put(output.path(), buildLazily(piece, output, sources.get(output.source())));
        }
    }

    private @Nullable byte[] readSource(PackType type, String path) {
        String[] parts = path.split("/", 3);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(parts[1], parts[2]);
        for (PackResources pack : lowerPacks.reversed()) {
            IoSupplier<InputStream> found = pack.getResource(type, id);
            if (found == null) continue;
            try (InputStream in = found.get()) {
                return in.readAllBytes();
            } catch (IOException e) {
                return null;
            }
        }
        return null;
    }

    private static IoSupplier<InputStream> buildLazily(MsdTransforms.Piece piece, MsdTransforms.Output output, byte[] source) {
        Supplier<byte[]> built = Suppliers.memoize(() -> {
            try {
                return MsdTransforms.build(piece, output, source);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return () -> {
            try {
                return new ByteArrayInputStream(built.get());
            } catch (RuntimeException e) {
                throw new IOException("Couldn't build " + output.path(), e);
            }
        };
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        return getFiles(type).get(type.getDirectory() + "/" + id.getNamespace() + "/" + id.getPath());
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        String prefix = type.getDirectory() + "/" + namespace + "/";
        getFiles(type).forEach((file, supplier) -> {
            if (!file.startsWith(prefix + path + "/")) return;
            output.accept(ResourceLocation.fromNamespaceAndPath(namespace, file.substring(prefix.length())), supplier);
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return getFiles(type).keySet().stream().map(file -> file.split("/", 3)[1]).collect(Collectors.toSet());
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    public @Nullable <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
        return null;
    }

    @Override
    public PackLocationInfo location() {
        return info;
    }

    @Override
    public void close() {}
}
