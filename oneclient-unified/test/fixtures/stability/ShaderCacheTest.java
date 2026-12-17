import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.CRC32;
import org.polyfrost.polydium.client.perf.SpirvCache;

public final class ShaderCacheTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory(Path.of(args[0]), "concurrent-");
        Path file = dir.resolve("same-shader.spv");
        byte[] source = new byte[4096];
        ByteBuffer.wrap(source).order(ByteOrder.LITTLE_ENDIAN).putInt(0x07230203).putInt(123);
        Files.write(file, new byte[]{1,2,3});
        final int workers = 12, rounds = 80;
        var barrier = new CyclicBarrier(workers);
        var tasks = new ArrayList<Future<?>>();
        try (var pool = Executors.newFixedThreadPool(workers)) {
            for (int i = 0; i < workers; i++) tasks.add(pool.submit(() -> {
                var input = ByteBuffer.wrap(source).asReadOnlyBuffer();
                for (int round = 0; round < rounds; round++) {
                    barrier.await(10, java.util.concurrent.TimeUnit.SECONDS);
                    SpirvCache.write(file, input);
                    if (input.position() != 0) throw new AssertionError("consumed input");
                }
                return null;
            }));
            for (var task : tasks) task.get();
        }
        // Simulate Windows reading a published shader with delete sharing disabled.
        if (System.getProperty("os.name").startsWith("Windows")) {
            var denyMove = (OpenOption)Class.forName("com.sun.nio.file.ExtendedOpenOption")
                .getField("NOSHARE_DELETE").get(null);
            try (var reader = FileChannel.open(file, StandardOpenOption.READ, denyMove)) {
                SpirvCache.write(file, ByteBuffer.wrap(source));
                if (reader.size() != source.length + 8) throw new AssertionError("cache entry changed");
            }
        }
        var flag = SpirvCache.class.getDeclaredField("warnedWrite");
        flag.setAccessible(true);
        if (flag.getBoolean(null)) throw new AssertionError("a concurrent writer failed");
        var data = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        var crc = new CRC32();
        crc.update(source);
        if (data.getInt() != 0x50505356 || data.getInt() != (int)crc.getValue() ||
                !Arrays.equals(data.array(), 8, data.limit(), source, 0, source.length))
            throw new AssertionError("unexpected shader payload or checksum");
        Files.delete(file);
        Files.delete(dir); // also checks that no temporary files were leaked
        System.out.println("PASS: " + workers * rounds + " concurrent shader writes, open reader, CRC and cleanup");
    }
}
