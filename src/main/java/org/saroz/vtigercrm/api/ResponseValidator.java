package org.saroz.vtigercrm.api;

import com.aventstack.extentreports.ExtentTest;
import com.aventstack.extentreports.Status;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import org.apache.logging.log4j.Logger;
import org.hamcrest.Matchers;

import java.util.Objects;

/**
 * <h2>ResponseValidator</h2>
 * A specialized assertion engine designed for comprehensive API response validation.
 * <p>
 * This class eliminates boilerplate assertion code by providing a fluent API. It is 
 * fully integrated with the framework's logging and reporting modules, ensuring that 
 * every validation step—whether successful or failed—is documented in real-time.
 * </p>
 * <p><b>Key Implementation Details:</b></p>
 * <ul>
 * <li><b>Traceability:</b> Detailed pass/fail logs are sent to Log4j and ExtentReports.</li>
 * <li><b>Thread Isolation:</b> Uses thread-specific instances passed from BaseTest.</li>
 * <li><b>Parsing Optimization:</b> Pre-calculates JsonPath to ensure high-speed assertions.</li>
 * </ul>
 *
 * @author Sandeep Kumar
 */
public class ResponseValidator {

    private final Response response;
    private final JsonPath jsonPath;
    
    /** Global references to reporting variables for the current thread context */
    private final Logger log;
    private final ExtentTest extentTest;

    /**
     * Constructs the ResponseValidator. Maps the thread-specific logger 
     * and report instances to local variables for optimized access.
     *
     * @param response   The {@link Response} object returned from the API call.
     * @param log        The Log4j Logger instance from BaseTest.
     * @param extentTest The ThreadLocal ExtentTest instance from BaseTest.
     * @throws IllegalArgumentException if the response is null.
     */
    public ResponseValidator(Response response, Logger log, ThreadLocal<ExtentTest> extentTest) {
        if (response == null) {
            throw new IllegalArgumentException("[FATAL] Cannot validate a null Response object.");
        }
        this.response = response;
        this.jsonPath = response.jsonPath();
        this.log = log;
        
        // Extracting the current thread's report instance for direct use
        this.extentTest = extentTest.get();
    }

    // ==========================================
    // STATUS CODE VALIDATION
    // ==========================================

    /**
     * Asserts that the HTTP status code matches the expected value.
     * <p>In case of mismatch, a detailed error is logged to both console and HTML report 
     * showing the expected vs actual codes before throwing an AssertionError.</p>
     *
     * @param expectedStatus The numerical HTTP status code (e.g. 200, 201, 400).
     * @return The current ResponseValidator instance for fluent assertion chaining.
     */
    public ResponseValidator validateStatusCode(int expectedStatus) {
        int actualStatus = response.getStatusCode();
        try {
            response.then().statusCode(expectedStatus);
            log.info("Status Code Match: [" + actualStatus + "]");
            extentTest.log(Status.PASS, "HTTP Status Code | Expected: [" + expectedStatus + "] | Actual: [" + actualStatus + "]");
        } catch (AssertionError e) {
            String errorMsg = "HTTP Status Mismatch! Expected: [" + expectedStatus + "] but found: [" + actualStatus + "]";
            log.error(errorMsg);
            extentTest.log(Status.FAIL, errorMsg);
            throw e;
        }
        return this;
    }

    // ==========================================
    // PERFORMANCE VALIDATION
    // ==========================================

    /**
     * Verifies that the API response time is within the acceptable threshold (SLA).
     * <p>Captures the actual execution time in milliseconds and logs it for performance tracking.</p>
     *
     * @param maxTimeMillis The maximum allowed time in milliseconds.
     * @return The current ResponseValidator instance for fluent assertion chaining.
     */
    public ResponseValidator validateResponseTime(long maxTimeMillis) {
        long actualTime = response.getTime();
        try {
            response.then().time(Matchers.lessThanOrEqualTo(maxTimeMillis));
            log.info("Performance Validation Passed: Response Time [" + actualTime + "ms]");
            extentTest.log(Status.PASS, "Response Time | Limit: [" + maxTimeMillis + "ms] | Actual: [" + actualTime + "ms]");
        } catch (AssertionError e) {
            String errorMsg = "SLA Violation! Response Time [" + actualTime + "ms] exceeded limit of [" + maxTimeMillis + "ms]";
            log.error(errorMsg);
            extentTest.log(Status.FAIL, errorMsg);
            throw e;
        }
        return this;
    }

    // ==========================================
    // JSON BODY VALIDATION
    // ==========================================

    /**
     * Validates a specific value within the JSON response body using GPath expressions.
     * <p>Compares the object found at the specified key with the expected value. 
     * Supports complex paths like 'data.users[0].name'.</p>
     *
     * @param jsonKey       The GPath expression to the JSON element.
     * @param expectedValue The expected object (String, Integer, Boolean, etc.)
     * @return The current ResponseValidator instance for fluent assertion chaining.
     */
    public ResponseValidator validateJsonField(String jsonKey, Object expectedValue) {
        Object actualValue = jsonPath.get(jsonKey);
        
        if (Objects.equals(actualValue, expectedValue)) {
            log.info("JSON Key [" + jsonKey + "] matches expected value: " + expectedValue);
            extentTest.log(Status.PASS, "Field Validation [" + jsonKey + "] | Value: " + expectedValue);
        } else {
            String errorMsg = String.format("JSON Value Mismatch! Key: [%s] | Expected: %s | Actual: %s", jsonKey, expectedValue, actualValue);
            log.error(errorMsg);
            extentTest.log(Status.FAIL, errorMsg);
            throw new AssertionError(errorMsg);
        }
        return this;
    }

    /**
     * Confirms that a specific JSON key is present in the response body.
     * <p>Does not validate the value, only ensures the key exists (is not null).</p>
     *
     * @param jsonKey The GPath expression to locate the field.
     * @return The current ResponseValidator instance for fluent assertion chaining.
     */
    public ResponseValidator validateFieldExists(String jsonKey) {
        if (jsonPath.get(jsonKey) != null) {
            log.info("Field Presence: [" + jsonKey + "] exists in the response.");
            extentTest.log(Status.PASS, "Verified existence of JSON field: [" + jsonKey + "]");
        } else {
            String errorMsg = "Missing Field! JSON key [" + jsonKey + "] was not found in the response body.";
            log.error(errorMsg);
            extentTest.log(Status.FAIL, errorMsg);
            throw new AssertionError(errorMsg);
        }
        return this;
    }

    // ==========================================
    // CONTENT & HEADER VALIDATION
    // ==========================================

    /**
     * Verifies that the raw response body contains a specific substring.
     * <p>Useful for checking generic messages or error descriptions in non-structured responses.</p>
     *
     * @param expectedText The text expected within the response body.
     * @return The current ResponseValidator instance for fluent assertion chaining.
     */
    public ResponseValidator validateBodyContains(String expectedText) {
        if (response.asString().contains(expectedText)) {
            log.info("Body Content: Expected text [" + expectedText + "] found.");
            extentTest.log(Status.PASS, "Response body contains: " + expectedText);
        } else {
            String errorMsg = "Body Validation Failure! Expected text [" + expectedText + "] not found in response.";
            log.error(errorMsg);
            extentTest.log(Status.FAIL, errorMsg);
            throw new AssertionError(errorMsg);
        }
        return this;
    }

    /**
     * Validates that an HTTP header matches the expected value.
     * <p>Comparison is performed in a case-insensitive manner for maximum reliability.</p>
     *
     * @param headerName    The HTTP header key (e.g. Content-Type).
     * @param expectedValue The expected string value of the header.
     * @return The current ResponseValidator instance for fluent assertion chaining.
     */
    public ResponseValidator validateHeader(String headerName, String expectedValue) {
        String actualValue = response.getHeader(headerName);
        if (expectedValue.equalsIgnoreCase(actualValue)) {
            log.info("Header Match: [" + headerName + "] = [" + actualValue + "]");
            extentTest.log(Status.PASS, "HTTP Header [" + headerName + "] | Value: " + actualValue);
        } else {
            String errorMsg = String.format("Header Mismatch for [%s] | Expected: %s | Actual: %s", headerName, expectedValue, actualValue);
            log.error(errorMsg);
            extentTest.log(Status.FAIL, errorMsg);
            throw new AssertionError(errorMsg);
        }
        return this;
    }

    /**
     * Direct accessor for the underlying Response object.
     * @return The raw RestAssured {@link Response} for custom logic.
     */
    public Response getResponse() {
        return this.response;
    }
}