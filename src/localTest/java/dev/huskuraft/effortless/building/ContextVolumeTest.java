package dev.huskuraft.effortless.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.huskuraft.effortless.building.pattern.Pattern;
import dev.huskuraft.effortless.building.pattern.Transformer;
import dev.huskuraft.effortless.building.structure.builder.BlockStructure;
import dev.huskuraft.effortless.building.structure.builder.standard.Floor;
import dev.huskuraft.universal.api.core.BlockInteraction;
import dev.huskuraft.universal.api.core.BlockPosition;
import dev.huskuraft.universal.api.core.Direction;
import dev.huskuraft.universal.api.math.Vector3i;

class ContextVolumeTest {

    private static BlockInteraction hit(int x, int y, int z) {
        var pos = new BlockPosition(x, y, z);
        return new BlockInteraction(pos.getCenter(), Direction.UP, pos, false);
    }

    private static BlockInteraction miss(int x, int y, int z) {
        var pos = new BlockPosition(x, y, z);
        return new BlockInteraction(pos.getCenter(), Direction.UP, pos, false, true);
    }

    private static Transformer transformer(float count) {
        return (Transformer) Proxy.newProxyInstance(Transformer.class.getClassLoader(), new Class<?>[]{Transformer.class}, (proxy, method, args) -> switch (method.getName()) {
            case "volumeMultiplier" -> count;
            case "isValid" -> true;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            case "toString" -> "Transformer(" + count + ")";
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    @Test
    void blockStructureVolumeSaturatesInsteadOfOverflowing() {
        assertEquals(0, BlockStructure.volume(Vector3i.ZERO));
        assertEquals(24, BlockStructure.volume(new Vector3i(2, 3, 4)));
        // 50_000 * 50_000 overflows 32-bit int to a negative value (-1_794_967_296)
        assertEquals(Integer.MAX_VALUE, BlockStructure.volume(new Vector3i(50_000, 50_000, 1)));
        // 65_536 * 65_536 overflows 32-bit int to 0
        assertEquals(Integer.MAX_VALUE, BlockStructure.volume(new Vector3i(65_536, 65_536, 1)));
        // 20_000_000^3 would even overflow 64-bit long
        assertEquals(Integer.MAX_VALUE, BlockStructure.volume(new Vector3i(20_000_000, 20_000_000, 20_000_000)));
    }

    // #264: distant coordinates (e.g. physics sub-levels) must not wrap negative and bypass volume limits
    @Test
    void distantCoordinatesStayOutOfBoundsAndSkipCollection() {
        var context = Context.defaultSet()
                .withBuildState(BuildState.PLACE_BLOCK)
                .withStructure(new Floor())
                .withNextInteraction(hit(0, 64, 0))
                .withNextInteraction(hit(50_000, 64, 50_000));

        assertEquals(Integer.MAX_VALUE, context.getVolume());
        assertFalse(context.isVolumeInBounds());
        assertEquals(0, context.collectInteractions().count());
    }

    @Test
    void outOfReachPreviewComputesRealVolumeAndSkipsOversizedCollection() {
        var context = Context.defaultSet()
                .withBuildState(BuildState.PLACE_BLOCK)
                .withBuildType(BuildType.PREVIEW)
                .withStructure(new Floor())
                .withNextInteraction(hit(0, 64, 0))
                .withNextInteraction(miss(20_000_000, 64, 20_000_000));

        assertTrue(context.isOutOfReach());
        assertEquals(Integer.MAX_VALUE, context.getVolume());
        assertFalse(context.isVolumeInBounds());
        assertEquals(0, context.collectInteractions().count());
    }

    @Test
    void patternMultiplierOverflowSaturatesToMaxInt() {
        var context = Context.defaultSet()
                .withBuildState(BuildState.PLACE_BLOCK)
                .withStructure(new Floor())
                .withPattern(new Pattern(true, List.of(transformer(1_000_000f))))
                .withNextInteraction(hit(0, 64, 0))
                .withNextInteraction(hit(99, 64, 99));

        assertEquals(Integer.MAX_VALUE, context.getVolume());
        assertFalse(context.isVolumeInBounds());
        assertEquals(0, context.collectInteractions().count());
    }

    @Test
    void inBoundsSelectionComputesExactVolumeAndCollectsBlocks() {
        var context = Context.defaultSet()
                .withBuildState(BuildState.PLACE_BLOCK)
                .withStructure(new Floor())
                .withNextInteraction(hit(0, 64, 0))
                .withNextInteraction(hit(2, 64, 3));

        assertEquals(12, context.getVolume());
        assertTrue(context.isVolumeInBounds());
        assertEquals(12, context.collectInteractions().count());
    }

}
