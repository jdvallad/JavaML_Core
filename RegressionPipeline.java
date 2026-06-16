package JavaML_Core;

/**
 * Standard pipeline for Regression tasks.
 * Evaluates models based on average loss/cost where lower is better.
 * 
 * Subclasses still need to implement evaluatePredictions() and generateSubmission().
 */
public abstract class RegressionPipeline extends BasePipeline {

    public RegressionPipeline(CoreConfig config) {
        super(config);
    }

    @Override
    public Matrix extractLabel(String[] values) throws Exception {
        double loss = Double.parseDouble(values[labelCol]);
        return Matrix.create(new double[] { loss });
    }

    @Override
    protected double calculateValidationMetric(NeuralNetwork model, StreamingIterator validator) throws Exception {
        return model.validate(validator); // Uses the cost function defined in the Config
    }

    @Override
    protected boolean isMetricImproving(double currentMetric, double bestMetric) {
        return currentMetric < bestMetric; // Lower cost/error is better
    }

    @Override
    protected String getMetricName() {
        return "Average Cost";
    }

    @Override
    protected void evaluatePredictions(NeuralNetwork model, StreamingIterator tester) throws Exception {
        System.out.println("\n--- Out-of-Sample Predictions ---");
        DataPair[] pairs = tester.get(0, config.displayCount);
        
        for (DataPair p : pairs) {
            double[] expectedArr = p.label.getCells();
            postProcessOutput(expectedArr);
            
            double[] predictedArr = model.compute(p.input).getCells();
            postProcessOutput(predictedArr);
            
            System.out.printf("Expected: %,10.2f | Predicted: %,10.2f\n", expectedArr[0], predictedArr[0]);
            Thread.sleep(100); // Small pause for the showcase effect
        }
    }
    
    @Override
    protected void generateSubmission(NeuralNetwork model, String testPath, String outputPath) throws Exception {
        System.out.println("\nGenerating Final Submission File...");
        
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.FileReader(config.originalTestPath));
             java.io.PrintWriter writer = new java.io.PrintWriter(config.rawSubmissionPath)) {
            writer.println(config.submissionHeader);
            reader.readLine(); // Skip header
            String line; int count = 0;
            while ((line = reader.readLine()) != null) {
                String id = line.split(",")[0];
                Matrix normalizedInput = parseUnlabeledLine(line);
                double[] predictedArr = model.compute(normalizedInput).getCells();
                postProcessOutput(predictedArr);
                writer.printf("%s,%.2f\n", id, predictedArr[0]);
                count++;
            }
            System.out.println("Wrote " + count + " predictions to " + config.rawSubmissionPath);
        }
    }
}