package ca.canada.inspection.model;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * One sample of a run and what the run learns about it. Its name is fixed when it is made; the
 * steps fill in the rest as they go: the input check its files and type, the search for primer sites its
 * contigs and its accepted sites ({@link Hits}). Where its files are in the output folder (the
 * mini-assembly of reads among them) is the pipeline's {@code SampleFiles}. Its accessors
 * return copies; it changes only through its own methods.
 */
public class Sample {

	/** What a sample's files hold. */
	public enum FileType {
		/** Assemblies or other sequences: searched as they are. */
		FASTA,
		/** Sequencing reads: baited and assembled first. */
		FASTQ,
		/** Neither by its name. */
		UNKNOWN
	}

	/**
	 * What kind of reads a sample of reads holds (since 3.0). A run analyses short reads; long reads are
	 * recognised and their sample left out ({@code InputCheck}), until a mode of their own.
	 */
	public enum Library {
		/** Reads of a short-read platform (Illumina, MGI, Element, Ion Torrent), single or paired. */
		SHORT_READS,
		/** Reads of a long-read platform (Nanopore, PacBio): not analysed in 3.0. */
		LONG_READS,
		/** Not reads, or not looked at yet. */
		UNKNOWN
	}

	private Library library = Library.UNKNOWN;

	/** The kind of reads the sample holds; {@link Library#UNKNOWN} for an assembly, or before the input check. */
	public Library library() {
		return library;
	}

	/** Sets the kind of reads the sample holds. */
	public void setLibrary(Library library) {
		this.library = java.util.Objects.requireNonNull(library, "library");
	}

	private final ArrayList<Path> sampleFiles = new ArrayList<>();
	private final Hits hits = new Hits();
	private final String name;
	private FileType fileType;

	/** A sample of this name, which names its files in the run's output folder and its rows in the reports. */
	public Sample(String name) {
		this.name = Objects.requireNonNull(name, "name");
	}

	public String getName() { return name; }

	/** The sample's files (one assembly, or the reads of one library), in name order; a copy. */
	public List<Path> files() { return List.copyOf(sampleFiles); }

	public void addFile(Path file) {
		sampleFiles.add(file);
		sortFiles();
	}

	/** In name order, whatever the case: s_r1 before s_R2, so the first file of a pair is read 1. */
	private void sortFiles() {
		sampleFiles.sort(Comparator.comparing((Path file) -> file.toString().toLowerCase(Locale.ROOT))
				.thenComparing(Path::toString));
	}

	public FileType getFileType() { return fileType; }
	public void setFileType(FileType fileType) { this.fileType = fileType; }

	/** The accepted hits on the sample's sequences, and their descriptions. */
	public Hits hits() { return hits; }

	/**

	 * Whether the sample is a read pair, two FASTQ files: the one rule for whether its pairs are merged,

	 * its merged and unmerged reads searched, and its reads tallied as pairs (it was written in four places).

	 */

	public boolean isPaired() { return isFastq() && sampleFiles.size() == 2; }


	public boolean isFastq() { return fileType == FileType.FASTQ; }
}
