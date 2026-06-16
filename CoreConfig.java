package JavaML_Core;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class CoreConfig {

    // --- HYPERPARAMETERS ---
    public int batchSize = 128;
    public double learningRate = 0.001;
    public double decayRate = 0.995;
    public int epochs = 10;
    public int patience = 0; // 0 means Early Stopping is disabled by default

    // --- ARCHITECTURE ---
    public int[] nodes;
    public String[] activations;
    public String costFunction;

    // --- Artifact Management ---
    public String loadModelPath = "";
    public String saveModelPath = "";

    // --- SPLIT SETTINGS ---
    public long randomSeed = 42L;
    public double trainSplit = 0.80;
    public double validationSplit = 0.10;

    // --- GENERIC DATA PIPELINE PATHS ---
    // The core library expects these to exist, but doesn't care what they are
    public String originalTrainPath;
    public String originalTestPath;
    public String rawSourcePath;
    public String rawTestPath;
    public String trainPath;
    public String validationPath;
    public String testPath;
    public String rawSubmissionPath;
    public String submissionHeader = "id,label";
    public int displayCount = 50;
    public boolean hasHeader = true;

    // --- GENERIC DATA METADATA ---
    public boolean[] isNumeric;
    public Set<Integer> forceCategorical = new HashSet<>();
    public Set<Integer> ignoreCols = new HashSet<>(); // Dynamically ignores ID if a submission is required
    public Map<Integer, Double> columnMeans = new HashMap<>();
    public Map<Integer, Double> columnStds = new HashMap<>();
    public Map<Integer, Map<String, Integer>> categoryMaps = new HashMap<>();
    public int totalInputFeatures;

    // --- TARGET METADATA (Classification vs Regression) ---
    public boolean isClassification = false;
    public Map<String, Integer> labelMap = new HashMap<>();
    public int totalOutputFeatures = 1; // Default to 1 for Regression

    public CoreConfig() {

    }

    public void scanDataSchema(String[] filesToScan, Set<Integer> ignoreCols, int labelCol) throws Exception {
        Map<Integer, Set<String>> uniqueCategories = new HashMap<>();
        Map<Integer, Double> sums = new HashMap<>();
        Map<Integer, Double> sqSums = new HashMap<>();
        Map<Integer, Long> counts = new HashMap<>();
        Set<String> uniqueLabels = new HashSet<>();

        boolean typesInferred = false;
        int numCols = 0;

        for (String file : filesToScan) {
            if (file == null || file.isEmpty())
                continue;

            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                if (this.hasHeader)
                    reader.readLine(); // Skip header

                String line;
                while ((line = reader.readLine()) != null) {
                    String[] values = line.split(",");

                    // 1. Infer the types based on the very first row of data
                    if (!typesInferred) {
                        numCols = values.length;
                        this.isNumeric = new boolean[numCols];
                        for (int i = 0; i < numCols; i++) {
                            if (ignoreCols.contains(i) || i == labelCol)
                                continue;

                            if (!forceCategorical.contains(i) && values[i].matches("-?\\d+(\\.\\d+)?")) {
                                this.isNumeric[i] = true;
                                sums.put(i, 0.0);
                                sqSums.put(i, 0.0);
                                counts.put(i, 0L);
                            } else {
                                this.isNumeric[i] = false;
                                uniqueCategories.put(i, new HashSet<>());
                            }
                        }

                        // Safety Net: Auto-detect classification if the target variable is text/categorical
                        if (labelCol >= 0 && labelCol < values.length && !values[labelCol].matches("-?\\d+(\\.\\d+)?")) {
                            this.isClassification = true;
                        }
                        typesInferred = true;
                    }

                    // 2. Accumulate stats or unique categories
                    for (int i = 0; i < numCols; i++) {
                        // Ensure we don't trip over out-of-bounds if the test set is missing the label
                        // column
                        if (ignoreCols.contains(i) || i >= values.length)
                            continue;

                        // Handle the target variable separately
                        if (i == labelCol) {
                            if (this.isClassification) uniqueLabels.add(values[i]);
                            continue;
                        }

                        if (isNumeric[i]) {
                            double val = Double.parseDouble(values[i]);
                            sums.put(i, sums.get(i) + val);
                            sqSums.put(i, sqSums.get(i) + (val * val)); // Magic variance trick
                            counts.put(i, counts.get(i) + 1);
                        } else {
                            uniqueCategories.get(i).add(values[i]);
                        }
                    }
                }
            }
        }

        // 3. Finalize Dictionaries and Stats
        this.totalInputFeatures = 0;
        for (int i = 0; i < numCols; i++) {
            if (ignoreCols.contains(i) || i == labelCol)
                continue;

            if (isNumeric[i]) {
                long count = counts.get(i);
                double mean = count > 0 ? sums.get(i) / count : 0;
                double variance = count > 0 ? (sqSums.get(i) / count) - (mean * mean) : 0;

                this.columnMeans.put(i, mean);
                this.columnStds.put(i, Math.sqrt(variance));
                this.totalInputFeatures += 1;
            } else {
                List<String> sortedList = new ArrayList<>(uniqueCategories.get(i));

                // Sort by length, then alphabetically
                Collections.sort(sortedList, (s1, s2) -> {
                    if (s1.length() != s2.length())
                        return Integer.compare(s1.length(), s2.length());
                    return s1.compareTo(s2);
                });

                Map<String, Integer> finalMap = new HashMap<>();
                for (int j = 0; j < sortedList.size(); j++) {
                    finalMap.put(sortedList.get(j), j);
                }

                this.categoryMaps.put(i, finalMap);
                this.totalInputFeatures += finalMap.size();
            }
        } // Close Step 3 loop

        // 4. Finalize Label Dictionary if Classification
        if (this.isClassification) {
            List<String> sortedLabels = new ArrayList<>(uniqueLabels);
            
            // Sort by length, then alphabetically (matching input features)
            Collections.sort(sortedLabels, (s1, s2) -> {
                if (s1.length() != s2.length())
                    return Integer.compare(s1.length(), s2.length());
                return s1.compareTo(s2);
            });
            
            for (int j = 0; j < sortedLabels.size(); j++) {
                this.labelMap.put(sortedLabels.get(j), j);
            }
            this.categoryMaps.put(labelCol, this.labelMap);
            this.totalOutputFeatures = this.labelMap.size();
        }
    }
}