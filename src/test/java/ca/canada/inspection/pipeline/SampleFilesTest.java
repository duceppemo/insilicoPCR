package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SampleFilesTest {

    @Test
    void sampleFileNamesFollowTheRunsLayout() {
        // The table of sites is a result, kept; the others are working files, removed with work/.
        SampleFiles files = SampleFiles.of(Path.of("sites"), Path.of("work"), "s");
        Path dir = Path.of("work", "s");
        assertEquals(dir, files.directory());
        assertEquals(Path.of("sites", "s.tsv"), files.sitesTable());
        assertEquals(dir.resolve("s_targetMatches.fastq.gz"), files.targetMatches());
        assertEquals(dir.resolve("s_doubleTargetMatches.fastq.gz"), files.doubleTargetMatches());
        assertEquals(dir.resolve("s_assembly.fasta"), files.assembly());
        assertEquals(dir.resolve("s_merged.fastq.gz"), files.mergedReads());
        assertEquals(dir.resolve("s_unmerged.fastq.gz"), files.unmergedReads());
        assertEquals(dir.resolve("s_baitedReads.fasta"), files.baitedReadsFasta());
        // Not .tsv, so that it is not taken for the sample's contig hits.
        assertEquals(dir.resolve("s_baitedReads.blast.txt"), files.baitedReadsHits());
        assertEquals(dir.resolve("s_extensionSeeds.fasta"), files.extensionSeeds());
        assertEquals(dir.resolve("s_extendedReads.fasta"), files.extendedReads());
        assertEquals(dir.resolve("s_extendedReads.blast.txt"), files.extendedReadsHits());
        assertEquals(dir.resolve("s_extensionCandidates.fasta"), files.extensionCandidates());
        assertEquals(dir.resolve("s_extensionCandidateReads.fastq.gz"), files.candidateReads());
    }
}
