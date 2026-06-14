package JavaML_Core;

public interface DataParser<T> {

    // Forces the parser to convert raw data into your neural network's required
    // format
    DataPair parse(T rawData) throws Exception;
}