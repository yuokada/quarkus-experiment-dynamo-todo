package io.github.yuokada.practice.presentation.rest;

import java.net.URI;
import java.util.concurrent.CompletionStage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

import org.jboss.logging.Logger;

import io.github.yuokada.practice.application.service.TodoAsyncService;
import io.github.yuokada.practice.domain.model.TodoTask;

@ApplicationScoped
@Path("/api/async/todos")
public class TodoAsyncResourceImpl implements TodoAsyncResource {

    private static final Logger LOGGER = Logger.getLogger(TodoAsyncResourceImpl.class);

    private final TodoAsyncService service;

    @Inject
    public TodoAsyncResourceImpl(TodoAsyncService service) {
        this.service = service;
    }

    @Override
    public CompletionStage<Response> keys() {
        return service.tasks()
                .onItem()
                .transform(list -> Response.ok(list).build())
                .subscribeAsCompletionStage();
    }

    @Override
    public CompletionStage<Response> detail(Integer id) {
        return service.task(id.toString())
                .onItem()
                .transform(
                        todoTask -> {
                            if (todoTask == null) {
                                return Response.status(Response.Status.NOT_FOUND).build();
                            }
                            return Response.ok(todoTask).build();
                        })
                .subscribeAsCompletionStage();
    }

    @Override
    public CompletionStage<Response> post(TodoTask task) {
        return service.create(task)
                .onItem()
                .transform(
                        todoTask ->
                                Response.created(URI.create("/api/async/todos/" + todoTask.id()))
                                        .entity(todoTask)
                                        .build())
                .subscribeAsCompletionStage();
    }

    @Override
    public CompletionStage<Response> put(Integer id, TodoTask task) {
        return service.update(id, task)
                .onItem()
                .transform(
                        todoTask -> {
                            if (todoTask == null) {
                                LOGGER.infof("Task ID not found: %d", id);
                                return Response.status(Response.Status.NOT_FOUND).build();
                            }
                            return Response.ok(todoTask).build();
                        })
                .subscribeAsCompletionStage();
    }

    @Override
    public CompletionStage<Response> delete(Integer id) {
        return service.delete(id)
                .onItem()
                .transform(
                        deleteResult ->
                                deleteResult
                                        ? Response.noContent().build()
                                        : Response.status(Response.Status.NOT_FOUND).build())
                .subscribeAsCompletionStage();
    }
}
