package JavaML_Core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.PrintWriter;
import java.util.HashSet;
import java.util.Set;

/**
 * Abstract superclass that orchestrates the standard Machine Learning pipeline.
 * Subclasses (like ClassificationPipeline or RegressionPipeline) only need to 
 * define how metrics are calculated and how outputs are displayed.
 */
public abstract class BasePipeline implements DataParser<String> {

    public CoreConfig config;
    public int labelCol = -1;

    public BasePipeline(CoreConfig config) {
        this.config = config;
    }

    // Default generic feature extraction
    public Matrix extractFeatures(String[] values) throws Exception {
        double[] input2D = new double[config.totalInputFeatures];
        int featureIndex = 0;
        for (int i = 0; i < values.length; i++) {
            if (config.ignoreCols.contains(i)) continue;
            if (i == labelCol) continue;
            if (config.isNumeric[i]) {
                double rawValue = Double.parseDouble(values[i]);
                double std = config.columnStds.getOrDefault(i, 1.0);
                input2D[featureIndex++] = (rawValue - config.columnMeans.getOrDefault(i, 0.0)) / (std == 0 ? 1.0 : std);
            } else {
                java.util.Map<String, Integer> map = config.categoryMaps.get(i);
                Integer categoryIndex = map != null ? map.get(values[i]) : null;
                int totalCategories = map != null ? map.size() : 0;
                for (int j = 0; j < totalCategories; j++) {
                    input2D[featureIndex++] = (categoryIndex != null && categoryIndex.intValue() == j) ? 1.0 : 0.0;
                }
            }
        }
        return Matrix.create(input2D);
    }

    public abstract Matrix extractLabel(String[] values) throws Exception;

    @Override
    public DataPair parse(String line) throws Exception {
        String[] values = line.split(",", -1);
        return new DataPair(extractFeatures(values), extractLabel(values));
    }

    public Matrix parseUnlabeledLine(String line) throws Exception {
        return extractFeatures(line.split(",", -1));
    }

    // Default Preprocess (Identity)
    protected void preprocessFile(String inputPath, String outputPath) throws Exception {
        if (inputPath == null || outputPath == null) return;
        if (!new File(inputPath).exists() || new File(outputPath).exists()) return;
        System.out.println("Preprocessing " + inputPath + " (Default Identity Copy)...");
        new File(outputPath).getParentFile().mkdirs();
        try (BufferedReader reader = new BufferedReader(new FileReader(inputPath));
             PrintWriter writer = new PrintWriter(outputPath)) {
            String line;
            while ((line = reader.readLine()) != null) {
                writer.println(line);
            }
        }
    }

    // Hook for reverse-transforming outputs (e.g., Math.exp for log-transformed labels)
    protected void postProcessOutput(double[] predictedValues) {
        // Identity by default (no-op)
    }

    // ==========================================
    // ABSTRACT METHODS (To be implemented by Subclasses)
    // ==========================================
    protected abstract double calculateValidationMetric(NeuralNetwork model, StreamingIterator validator) throws Exception;
    protected abstract boolean isMetricImproving(double currentMetric, double bestMetric);
    protected abstract String getMetricName();
    protected abstract void evaluatePredictions(NeuralNetwork model, StreamingIterator tester) throws Exception;
    protected abstract void generateSubmission(NeuralNetwork model, String testPath, String outputPath) throws Exception;

    // ==========================================
    // SHARED PIPELINE LOGIC
    // ==========================================
    public void execute() throws Exception {
        if (config.originalTrainPath != null && config.rawSourcePath != null) {
            preprocessFile(config.originalTrainPath, config.rawSourcePath);
        }
        if (config.originalTestPath != null && config.rawTestPath != null) {
            preprocessFile(config.originalTestPath, config.rawTestPath);
        }

        DataSplitter.generateSplitsIfMissing(config);

        // If we have a Kaggle-style test set and submission, automatically ignore the ID column
        if (config.originalTestPath != null && config.rawSubmissionPath != null) {
            config.ignoreCols.add(0);
        }

        if (labelCol == -1) {
            try (BufferedReader br = new BufferedReader(new FileReader(config.rawSourcePath))) {
                String h = br.readLine();
                if (h != null) labelCol = h.split(",").length - 1;
            }
        }

        System.out.println("Initiating one-time metadata scan...");
        config.scanDataSchema(new String[] { config.rawSourcePath, config.rawTestPath }, config.ignoreCols, labelCol);
        config.nodes[0] = config.totalInputFeatures;
        config.nodes[config.nodes.length - 1] = config.totalOutputFeatures;

        System.out.println("Loading data streams...");
        StreamingIterator trainer = new StreamingIterator(config.batchSize, config.trainPath, config.hasHeader, this);
        StreamingIterator validator = new StreamingIterator(config.batchSize, config.validationPath, config.hasHeader, this);
        StreamingIterator tester = new StreamingIterator(config.batchSize, config.testPath, config.hasHeader, this);

        NeuralNetwork model;
        new File(config.saveModelPath).getParentFile().mkdirs();

        if (new File(config.loadModelPath).exists()) {
            System.out.println("Loading neural network architecture...");
            model = NeuralNetwork.load(config.loadModelPath);
        } else {
            System.out.println("Creating neural network architecture...");
            model = NeuralNetwork.createModel(config.nodes, config.activations, config.costFunction);
        }
        model.printStructure();

        trainModel(model, trainer, validator);
        evaluatePredictions(model, tester);
        if (config.originalTestPath != null && config.rawSubmissionPath != null) {
            generateSubmission(model, config.rawTestPath, config.rawSubmissionPath);
        }
    }

    private void trainModel(NeuralNetwork model, StreamingIterator trainer, StreamingIterator validator) throws Exception {
        System.out.println("\nInitializing training pipeline...");
        
        double bestMetric = calculateValidationMetric(model, validator);
        System.out.printf("Baseline Validation %s (Epoch 0): %.2f\n\n", getMetricName(), bestMetric);

        double currentLearningRate = config.learningRate;
        long totalStartTime = System.currentTimeMillis();
        int epochsWithoutImprovement = 0;

        for (int epoch = 1; epoch <= config.epochs; epoch++) {
            long epochStartTime = System.currentTimeMillis();
            int[] trainingStats = model.train(trainer, currentLearningRate);
            
            double currentMetric = calculateValidationMetric(model, validator);

            if (isMetricImproving(currentMetric, bestMetric)) {
                System.out.println(">>> New best model found! Saving weights to " + config.saveModelPath);
                bestMetric = currentMetric;
                model.save(config.saveModelPath);
                epochsWithoutImprovement = 0;
            } else {
                epochsWithoutImprovement++;
            }

            double epochTimeSec = (System.currentTimeMillis() - epochStartTime) / 1000.0;
            System.out.printf("[Epoch %d | %5.2fs] LR: %.5f | Rows: %,d | Val %s: %.2f\n",
                    epoch, epochTimeSec, currentLearningRate, trainingStats[1], getMetricName(), currentMetric);

            currentLearningRate *= config.decayRate;
            
            if (config.patience > 0 && epochsWithoutImprovement >= config.patience) {
                System.out.println("\nEarly stopping triggered! Validation metric hasn't improved for " + config.patience + " epochs.");
                break;
            }
        }

        double totalTimeMin = (System.currentTimeMillis() - totalStartTime) / 60000.0;
        System.out.printf("\nPipeline Complete in %.2f minutes!\n", totalTimeMin);
    }
}