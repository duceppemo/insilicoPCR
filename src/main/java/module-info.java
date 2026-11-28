module ca.canada.inspection.insilicopcr {
    requires javafx.controls;
    requires java.desktop;
    // The computer's memory, which sizes the BBTools programs' (ChildJavaMemory).
    requires jdk.management;

    requires org.apache.commons.cli;

    exports ca.canada.inspection.insilicopcr;
    exports ca.canada.inspection.model;
    exports ca.canada.inspection.gel;
    exports ca.canada.inspection.dispatchpcr;
    exports ca.canada.inspection.finder;
    exports ca.canada.inspection.pcr;
    exports ca.canada.inspection.report;
    exports ca.canada.inspection.pipeline;
    exports ca.canada.inspection.util;
}
