package io.github.yuokada.practice.infrastructure.dynamodb;

import java.util.Map;

import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.mapper.StaticAttributeTags;
import software.amazon.awssdk.enhanced.dynamodb.mapper.StaticTableSchema;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

import io.github.yuokada.practice.domain.model.TodoTask;

public class TodoTaskItem {

    public static final TableSchema<TodoTaskItem> TABLE_SCHEMA = StaticTableSchema.builder(TodoTaskItem.class)
            .newItemSupplier(TodoTaskItem::new)
            .addAttribute(
                    Integer.class,
                    a -> a.name("id")
                            .getter(TodoTaskItem::getId)
                            .setter(TodoTaskItem::setId)
                            .tags(StaticAttributeTags.primaryPartitionKey()))
            .addAttribute(
                    String.class,
                    a -> a.name("title").getter(TodoTaskItem::getTitle).setter(TodoTaskItem::setTitle))
            .addAttribute(
                    Boolean.class,
                    a -> a.name("completed").getter(TodoTaskItem::getCompleted).setter(TodoTaskItem::setCompleted))
            .addAttribute(
                    Long.class,
                    a -> a.name("createdAt").getter(TodoTaskItem::getCreatedAt).setter(TodoTaskItem::setCreatedAt))
            .addAttribute(
                    Long.class,
                    a -> a.name("updatedAt").getter(TodoTaskItem::getUpdatedAt).setter(TodoTaskItem::setUpdatedAt))
            .build();

    private Integer id;
    private String title;
    private Boolean completed;
    private Long createdAt;
    private Long updatedAt;

    public TodoTaskItem() {}

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Boolean getCompleted() {
        return completed;
    }

    public void setCompleted(Boolean completed) {
        this.completed = completed;
    }

    public Long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Long createdAt) {
        this.createdAt = createdAt;
    }

    public Long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public static TodoTaskItem from(TodoTask task) {
        TodoTaskItem item = new TodoTaskItem();
        item.setId(task.id());
        item.setTitle(task.title());
        item.setCompleted(task.isCompleted());
        item.setCreatedAt(task.createdAt());
        item.setUpdatedAt(task.updatedAt());
        return item;
    }

    static UpdateItemRequest updateRequest(String tableName, Integer id, TodoTask task) {
        return UpdateItemRequest.builder()
                .tableName(tableName)
                .key(Map.of("id", AttributeValue.fromN(id.toString())))
                .conditionExpression("attribute_exists(#id)")
                .updateExpression("SET #title = :title, #completed = :completed, #updatedAt = :updatedAt")
                .expressionAttributeNames(
                        Map.of("#id", "id", "#title", "title", "#completed", "completed", "#updatedAt", "updatedAt"))
                .expressionAttributeValues(Map.of(
                        ":title", AttributeValue.fromS(task.title()),
                        ":completed", AttributeValue.fromBool(task.isCompleted()),
                        ":updatedAt", AttributeValue.fromN(Long.toString(System.currentTimeMillis()))))
                .returnValues(ReturnValue.ALL_NEW)
                .build();
    }

    public TodoTask toTask() {
        return new TodoTask(id, title, completed, createdAt, updatedAt);
    }
}
