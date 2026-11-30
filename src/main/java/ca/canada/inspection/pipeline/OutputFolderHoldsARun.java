package ca.canada.inspection.pipeline;

/**
 * The output folder already holds a run's files (since 3.0: one run, one folder). A run written beside another,
 * or over it, left a folder whose files were not all of one run.
 */
public final class OutputFolderHoldsARun extends PipelineException {
    public OutputFolderHoldsARun(String message) {
        super(message);
    }
}
