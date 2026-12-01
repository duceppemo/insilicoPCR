package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.PrimerPanel;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Run contexts for tests of the steps that only write files. */
final class TestContexts {
    private TestContexts() {
    }

    /** A context writing to {@code output}, with stand-in tool folders and no primer. */
    static PipelineContext writingTo(Path output, Map<String, Sample> samples) {
        return writingTo(output, samples, PrimerPanel.of(Map.of()));
    }

    /** As {@link #writingTo(Path, Map)}, with the primers of the run. */
    static PipelineContext writingTo(Path output, Map<String, Sample> samples, PrimerPanel primers) {
        PipelineConfig config = PipelineConfig.builder(output.resolveSibling("input"), output, output.resolve("primers.fasta")).threads(1).build();
        RuntimeDependencies dependencies = new RuntimeDependencies(new AppPaths.RuntimeLayout(output,
                output.resolve("bbmap"), output.resolve("java")));
        PipelineDirectories directories = PipelineDirectories.of(output);
        return new PipelineContext(config, dependencies, directories, samples, primers, 1, new java.util.ArrayList<>(),
                RunMonitor.CONSOLE);
    }
}
