package JavaML_Core;

/**
 * Standard pipeline for Classification tasks.
 * Evaluates models based on Accuracy (%) where higher is better.
 * 
 * Subclasses still need to implement evaluatePredictions() and generateSubmission().
 */
public abstract class ClassificationPipeline extends BasePipeline {

    public ClassificationPipeline(CoreConfig config) {
        super(config);
    }

    @Override
    public Matrix extractLabel(String[] values) throws Exception {
        java.util.Map<String, Integer> labelMap = config.categoryMaps.get(labelCol);
        int numClasses = labelMap.size();
        double[] labels = new double[numClasses];
        Integer idx = labelMap.get(values[labelCol]);
        if (idx != null) labels[idx] = 1.0;
        return Matrix.create(labels);
    }

    @Override
    protected double calculateValidationMetric(NeuralNetwork model, StreamingIterator validator) throws Exception {
        return model.getClassifierAccuracy(validator);
    }

    @Override
    protected boolean isMetricImproving(double currentMetric, double bestMetric) {
        return currentMetric > bestMetric; // Higher accuracy is better
    }

    @Override
    protected String getMetricName() {
        return "Accuracy";
    }

    @Override
    protected void evaluatePredictions(NeuralNetwork model, StreamingIterator tester) throws Exception {
        System.out.println("\n--- Out-of-Sample Predictions ---");
        DataPair[] pairs = tester.get(0, config.displayCount);

        String[] labels = new String[config.totalOutputFeatures];
        config.labelMap.forEach((k, v) -> labels[v] = k);

        for (DataPair p : pairs) {
            double[] expectedArr = p.label.getCells();
            postProcessOutput(expectedArr);
            int actual = 0;
            for (int i = 1; i < expectedArr.length; i++) {
                if (expectedArr[i] > expectedArr[actual]) actual = i;
            }
            
            double[] predictedArr = model.compute(p.input).getCells();
            postProcessOutput(predictedArr);
            int pred = 0;
            for (int i = 1; i < predictedArr.length; i++) {
                if (predictedArr[i] > predictedArr[pred]) pred = i;
            }

            System.out.printf("Expected: %s | Predicted: %s %s\n", labels[actual], labels[pred], (pred == actual ? "✓" : "✗"));
            Thread.sleep(100); // Small pause for the showcase effect
        }
    }

    @Override
    protected void generateSubmission(NeuralNetwork model, String testPath, String outputPath) throws Exception {
        System.out.println("\nGenerating Final Submission File...");
        String[] labels = new String[config.totalOutputFeatures];
        config.labelMap.forEach((k, v) -> labels[v] = k);

        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.FileReader(config.originalTestPath));
             java.io.PrintWriter writer = new java.io.PrintWriter(config.rawSubmissionPath)) {
            writer.println(config.submissionHeader);
            reader.readLine();
            String line; int count = 0;
            while ((line = reader.readLine()) != null) {
                String id = line.split(",")[0];
                Matrix normalizedInput = parseUnlabeledLine(line);
                
                double[] predictedArr = model.compute(normalizedInput).getCells();
                postProcessOutput(predictedArr);
                int pred = 0;
                for (int i = 1; i < predictedArr.length; i++) {
                    if (predictedArr[i] > predictedArr[pred]) pred = i;
                }
                
                writer.printf("%s,%s\n", id, labels[pred]);
                count++;
            }
            System.out.println("Wrote " + count + " predictions to " + config.rawSubmissionPath);
        }
    }
}