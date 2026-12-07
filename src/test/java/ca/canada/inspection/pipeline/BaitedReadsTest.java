package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BaitedReadsTest {

    @Test
    void theReadsWrittenAreReadBackWithTheirLengthsDescriptionsAndMates(@TempDir Path dir) throws IOException {
        // #184: write holds nothing per read; readSet gives, from the file, what write gave up to 3.1.1.
        Path merged = Files.writeString(dir.resolve("merged.fq"),
                "@m1 a description\tand a tab\nACGTACGT\n+\nIIIIIIII\n@m2\nACG\n+\nIII\n");
        Path unmerged = Files.writeString(dir.resolve("unmerged.fq"),
                "@p1/1\nAAAA\n+\nIIII\n@p1/2\nCCCCC\n+\nIIIII\n@p2/1 x\nGG\n+\nII\n@p2/2 y\nTTT\n+\nIII\n");
        Path fasta = dir.resolve("baited.fasta");

        BaitedReads.Written written = BaitedReads.write(List.of(merged, unmerged), true, fasta);
        assertEquals(6, written.records());
        assertEquals(2, written.firstMate());
        assertEquals(Files.size(fasta), written.bytes());

        BaitedReads.ReadSet reads = BaitedReads.readSet(fasta, written);
        assertEquals(Map.of("read_0", 8, "read_1", 3, "read_2", 4, "read_3", 5, "read_4", 2, "read_5", 3),
                reads.lengths());
        assertEquals(Map.of("read_0", "m1 a description\tand a tab", "read_1", "m2", "read_2", "p1/1",
                "read_3", "p1/2", "read_4", "p2/1 x", "read_5", "p2/2 y"), reads.descriptions());
        assertEquals(Map.of("read_2", "read_2", "read_3", "read_2", "read_4", "read_4", "read_5", "read_4"),
                reads.fragments(), "consecutive unmerged mates share a fragment");

        // Unpaired: no mates.
        BaitedReads.Written single = BaitedReads.write(List.of(merged), false, fasta);
        assertEquals(-1, single.firstMate());
        assertEquals(Map.of(), BaitedReads.readSet(fasta, single).fragments());
        assertEquals(0, BaitedReads.write(List.of(), true, fasta).records());
    }
}
