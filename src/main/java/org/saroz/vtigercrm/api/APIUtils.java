package org.saroz.vtigercrm.api;
import java.util.Map;
import org.apache.logging.log4j.Logger;
import org.saroz.vtigercrm.utilities.ConfigReader;
import com.aventstack.extentreports.ExtentTest;
import com.aventstack.extentreports.Status;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;

/**
 * <h2>APIUtils</h2>
 * Provides a high-level, fluent abstraction layer over the RestAssured library for API automation.
 * * <p><b>Design Objectives:</b></p>
 * <ul>
 * <li><b>Thread Safety:</b> Utilizes ThreadLocal for RequestSpecification to prevent data contamination during parallel execution.</li>
 * <li><b>Traceability:</b> Integrates seamlessly with Log4j and ExtentReports (via ThreadLocal) to provide a dual-layer execution trail.</li>
 * <li><b>Fluent Interface:</b> Supports method chaining for readable and maintainable test scripts.</li>
 * <li><b>State Management:</b> Automatically resets the request state after every execution to ensure test isolation.</li>
 * </ul>
 *
 * @author Sandeep Kumar
 */
public class APIUtils {

    private final ConfigReader config;
    private final String baseURI;
    private final String email;
    private final String apiKey;

    /**
     * Thread-local storage for the RequestSpecification to isolate HTTP request 
     * configurations between concurrent threads.
     */
    private final ThreadLocal<RequestSpecification> requestSpecThread = new ThreadLocal<>();

    /** Reference to the global Log4j Logger instance from BaseTest. */
    private final Logger log;

    /** Reference to the ThreadLocal ExtentTest instance managed by BaseTest/ExtentManager. */
    private final ThreadLocal<ExtentTest> extentTest;

    /**
     * Constructs a new APIUtils instance and initializes core API configurations.
     * It maps the logging and reporting objects to the current thread's context.
     *
     * @param log        The static Logger instance for console and file logging.
     * @param extentTest The ThreadLocal ExtentTest instance for generating the HTML report.
     */
    public APIUtils(Logger log, ThreadLocal<ExtentTest> extentTest) {
        this.log = log;
        this.extentTest = extentTest;
        this.config = new ConfigReader();

        // Validate and retrieve mandatory configuration parameters
        this.baseURI = validate(config.getBaseurl(), "Base URL");
        this.email = validate(config.getApiEmail(), "API Email");
        this.apiKey = validate(config.getApiKey(), "API Key");

        // Set up the initial request specification
        initializeRequest();
    }

    /**
     * Bootstraps a fresh RequestSpecification object for the current thread.
     * This method resets the request state, setting the Base URI and Content-Type 
     * to ensure no residual data from previous calls affects the current execution.
     */
    private void initializeRequest() {
        RequestSpecification spec = RestAssured.given()
                .baseUri(this.baseURI)
                .contentType(ContentType.JSON);

        // Enables detailed console logging if the 'debug' system property is set to true
        if ("true".equalsIgnoreCase(System.getProperty("debug"))) {
            spec.log().all();
        }
        requestSpecThread.set(spec);
    }

    /**
     * Performs a critical validation on configuration strings.
     * If a value is null or empty, it logs a fatal error and terminates the test.
     *
     * @param value The configuration string to be validated.
     * @param field The logical name of the field for reporting purposes.
     * @return The sanitized (trimmed) configuration value.
     * @throws RuntimeException If the configuration is missing or invalid.
     */
    private String validate(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            String error = "[FATAL] Missing configuration value for: " + field;
            log.error(error);
            if (extentTest.get() != null) {
                extentTest.get().log(Status.FAIL, error);
            }
            throw new RuntimeException(error);
        }
        return value.trim();
    }

    // ==========================================
    // AUTHENTICATION BUILDERS
    // ==========================================

    /**
     * Configures the current request with Preemptive Basic Authentication.
     * Uses the email and API key defined in the global configuration file.
     *
     * @return The current APIUtils instance for further method chaining.
     */
    public APIUtils useBasicAuth() {
        log.info("Configuring Preemptive Basic Authentication.");
        extentTest.get().log(Status.INFO, "Authentication: Applying Basic Auth with configured credentials.");
        requestSpecThread.get().auth().preemptive().basic(email, apiKey);
        return this;
    }

    /**
     * Attaches a Bearer Token to the Authorization header for JWT-based security.
     *
     * @param token The raw authorization token string.
     * @return The current APIUtils instance for further method chaining.
     */
    public APIUtils useBearerToken(String token) {
        log.info("Attaching Bearer Token to the request header.");
        extentTest.get().log(Status.INFO, "Authentication: Bearer Token applied to headers.");
        requestSpecThread.get().header("Authorization", "Bearer " + token);
        return this;
    }

    // ==========================================
    // REQUEST CONFIGURATION METHODS
    // ==========================================

    /**
     * Adds a collection of custom headers to the current request.
     *
     * @param headers A Map containing header names and their corresponding values.
     * @return The current APIUtils instance for further method chaining.
     */
    public APIUtils setHeaders(Map<String, String> headers) {
        log.info("Injecting custom headers: " + headers.keySet());
        extentTest.get().log(Status.INFO, "Request: Custom headers updated.");
        requestSpecThread.get().headers(headers);
        return this;
    }

    /**
     * Appends query parameters to the target URL.
     *
     * @param params A Map representing query keys and values.
     * @return The current APIUtils instance for further method chaining.
     */
    public APIUtils setQueryParams(Map<String, ?> params) {
        log.info("Setting Query Parameters: " + params);
        extentTest.get().log(Status.INFO, "Request: Query parameters configured.");
        requestSpecThread.get().queryParams(params);
        return this;
    }

    /**
     * Sets the request payload (Body). This supports multiple formats including 
     * POJOs (auto-serialized to JSON), Maps, or raw JSON Strings.
     *
     * @param body The object to be transmitted as the request body.
     * @return The current APIUtils instance for further method chaining.
     */
    public APIUtils setBody(Object body) {
        log.info("Attaching payload to the request body.");
        extentTest.get().log(Status.INFO, "Request: Body payload successfully attached.");
        requestSpecThread.get().body(body);
        return this;
    }

    // ==========================================
    // HTTP METHOD IMPLEMENTATIONS
    // ==========================================

    /** Executes a GET request on the specified endpoint. */
    public Response get(String endpoint) { return execute("GET", endpoint); }

    /** Executes a POST request on the specified endpoint. */
    public Response post(String endpoint) { return execute("POST", endpoint); }

    /** Executes a PUT request on the specified endpoint. */
    public Response put(String endpoint) { return execute("PUT", endpoint); }

    /** Executes a PATCH request on the specified endpoint. */
    public Response patch(String endpoint) { return execute("PATCH", endpoint); }

    /** Executes a DELETE request on the specified endpoint. */
    public Response delete(String endpoint) { return execute("DELETE", endpoint); }

    // ==========================================
    // CORE EXECUTION ENGINE
    // ==========================================

    /**
     * A centralized execution engine that manages the HTTP lifecycle.
     * * <p>This method performs the following actions:</p>
     * <ol>
     * <li>Logs the initiation of the request to Log4j and ExtentReports.</li>
     * <li>Dispatches the request using the appropriate HTTP verb.</li>
     * <li>Captures the response and logs the status code.</li>
     * <li>Handles exceptions and marks the report as failed if the call errors out.</li>
     * <li><b>Finalize:</b> Resets the RequestSpecification to ensure thread isolation for the next call.</li>
     * </ol>
     *
     * @param method   The HTTP method (GET, POST, PUT, DELETE, PATCH).
     * @param endpoint The relative URI path.
     * @return The {@link Response} object received from the server.
     */
    private Response execute(String method, String endpoint) {
        log.info("Initiating [" + method + "] request to: " + endpoint);
        extentTest.get().log(Status.INFO, "API Call: [" + method + "] Endpoint: " + endpoint);

        try {
            Response response = switch (method.toUpperCase()) {
                case "GET"    -> requestSpecThread.get().get(endpoint);
                case "POST"   -> requestSpecThread.get().post(endpoint);
                case "PUT"    -> requestSpecThread.get().put(endpoint);
                case "PATCH"  -> requestSpecThread.get().patch(endpoint);
                case "DELETE" -> requestSpecThread.get().delete(endpoint);
                default -> throw new IllegalArgumentException("Unsupported HTTP Method: " + method);
            };

            int statusCode = response.getStatusCode();
            log.info("Transaction Complete. Status Code: " + statusCode);
            extentTest.get().log(Status.PASS, "Response received. Status Code: " + statusCode);

            return response;

        } catch (Exception e) {
            log.error("Execution Error during API call: " + e.getMessage());
            extentTest.get().log(Status.FAIL, "API Failure Detail: " + e.getMessage());
            throw e;
        } finally {
            // Guarantees that the request spec is reset even if the execution fails
            initializeRequest();
        }
    }

    /**
     * Explicitly cleans up the thread-local request specification. 
     * Recommended to be called in the @AfterMethod or @AfterClass configuration.
     */
    public void cleanup() {
        requestSpecThread.remove();
    }
}