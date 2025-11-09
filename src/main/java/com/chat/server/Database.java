package com.chat.server;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;

import static com.mongodb.client.model.Filters.eq;


public class Database {
private final MongoClient mongoClient;
private final MongoDatabase database;
private final MongoCollection<Document> users;


public Database(String connectionString) {
ConnectionString connString = new ConnectionString(connectionString);
MongoClientSettings settings = MongoClientSettings.builder()
.applyConnectionString(connString)
.build();
mongoClient = MongoClients.create(settings);
database = mongoClient.getDatabase(connString.getDatabase() == null ? "chatapp" : connString.getDatabase());
users = database.getCollection("users");
}


public boolean registerUser(String username, String password) {
if (users.find(eq("username", username)).first() != null) return false;
Document doc = new Document("username", username)
.append("password", password);
users.insertOne(doc);
return true;
}

public boolean authenticate(String username, String password) {
Document found = users.find(eq("username", username)).first();
if (found == null) return false;
return password.equals(found.getString("password"));
}


public void close() {
mongoClient.close();
}
}
