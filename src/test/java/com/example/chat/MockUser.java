package com.example.chat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.websocket.*;
import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

class MockUser extends Endpoint implements AutoCloseable {
	private final BlockingQueue<JsonObject> events = new LinkedBlockingQueue<>();
	private final Session                   session;

	MockUser(String token, int port) throws DeploymentException, IOException {
		ClientEndpointConfig config = ClientEndpointConfig.Builder.create()
		                                                          .configurator(
				                                                          new ClientEndpointConfig.Configurator() {
					                                                          @Override
					                                                          public void beforeRequest(
							                                                          Map<String, List<String>> headers) {
						                                                          headers.put("accessToken",
						                                                                      Collections.singletonList(
								                                                                      token));
					                                                          }
				                                                          }).build();
		session = ContainerProvider.getWebSocketContainer().connectToServer(this, config,
		                                                                    URI.create("ws://127.0.0.1:" + port +
		                                                                               "/chat"));
	}

	@Override
	public void onOpen(Session session, EndpointConfig config) {
		session.addMessageHandler(String.class, (MessageHandler.Whole<String>) message ->
				events.add(JsonParser.parseString(message).getAsJsonObject()));
	}

	void heartbeat() throws IOException {
		session.getBasicRemote().sendText("{\"event\":\"heartbeat\"}");
	}

	JsonObject next() throws InterruptedException {
		JsonObject event = events.poll(5, TimeUnit.SECONDS);
		if (event == null) {
			throw new AssertionError("Timed out waiting for WebSocket event");
		}
		return event;
	}

	@Override
	public void close() throws IOException {
		session.close();
	}
}
