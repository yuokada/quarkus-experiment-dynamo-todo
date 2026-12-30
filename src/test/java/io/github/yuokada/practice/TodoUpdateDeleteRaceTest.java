package io.github.yuokada.practice;

import java.net.URI;
import java.time.Duration;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import org.junit.jupiter.api.Test;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.interceptor.Context;
import software.amazon.awssdk.core.interceptor.ExecutionAttributes;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import io.github.yuokada.practice.domain.model.TodoTask;
import io.github.yuokada.practice.infrastructure.dynamodb.DynamoDbTodoAsyncRepository;
import io.github.yuokada.practice.infrastructure.dynamodb.DynamoDbTodoRepository;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@QuarkusTestResource(DynamoDbLocalResource.class)
class TodoUpdateDeleteRaceTest {

    private static final TodoTask UPDATE = new TodoTask(null, "updated task", true, 0, 0);
    private static final StaticCredentialsProvider CREDENTIALS =
            StaticCredentialsProvider.create(AwsBasicCredentials.create("dummy", "dummy"));

    @Inject
    DynamoDbTodoRepository repository;

    @ConfigProperty(name = "app.dynamodb.endpoint-override")
    URI endpoint;

    @ConfigProperty(name = "app.dynamodb.table.todo")
    String todoTable;

    @ConfigProperty(name = "app.dynamodb.table.counter")
    String counterTable;

    @Test
    void synchronousUpdateDoesNotRecreateDeletedTodo() {
        int id = repository.create(new TodoTask(null, "sync race", false, 0, 0)).id();
        try (var client = DynamoDbClient.builder()
                .endpointOverride(endpoint)
                .region(Region.AP_NORTHEAST_1)
                .credentialsProvider(CREDENTIALS)
                .httpClientBuilder(UrlConnectionHttpClient.builder())
                .overrideConfiguration(config -> config.addExecutionInterceptor(deleteBeforeWrite(id)))
                .build()) {
            var enhanced =
                    DynamoDbEnhancedClient.builder().dynamoDbClient(client).build();
            var updatingRepository = new DynamoDbTodoRepository(client, enhanced, todoTable, counterTable);

            assertNull(updatingRepository.update(id, UPDATE));
        }
        assertNull(repository.findById(id));
    }

    @Test
    void asynchronousUpdateDoesNotRecreateDeletedTodo() {
        int id =
                repository.create(new TodoTask(null, "async race", false, 0, 0)).id();
        try (var client = DynamoDbAsyncClient.builder()
                .endpointOverride(endpoint)
                .region(Region.AP_NORTHEAST_1)
                .credentialsProvider(CREDENTIALS)
                .overrideConfiguration(config -> config.addExecutionInterceptor(deleteBeforeWrite(id)))
                .build()) {
            var enhanced =
                    DynamoDbEnhancedAsyncClient.builder().dynamoDbClient(client).build();
            var updatingRepository = new DynamoDbTodoAsyncRepository(client, enhanced, todoTable, counterTable);

            assertNull(updatingRepository.update(id, UPDATE).await().atMost(Duration.ofSeconds(10)));
        }
        assertNull(repository.findById(id));
    }

    private ExecutionInterceptor deleteBeforeWrite(int id) {
        return new ExecutionInterceptor() {
            @Override
            public void beforeExecution(Context.BeforeExecution context, ExecutionAttributes attributes) {
                // Delete after any preliminary read and before the update reaches DynamoDB.
                if (context.request() instanceof PutItemRequest || context.request() instanceof UpdateItemRequest) {
                    assertTrue(repository.delete(id));
                }
            }
        };
    }
}
