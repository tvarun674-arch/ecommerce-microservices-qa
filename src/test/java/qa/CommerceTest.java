package qa;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import com.github.tomakehurst.wiremock.WireMockServer;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.concurrent.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class CommerceTest {
 static WireMockServer wire=new WireMockServer(0);
 static {wire.start();}
 @DynamicPropertySource static void props(DynamicPropertyRegistry r){r.add("payment.url",wire::baseUrl);}
 @LocalServerPort int port;
 @Autowired RabbitTemplate rabbit;
 @BeforeEach void setup(){wire.resetAll();wire.stubFor(post(urlEqualTo("/charge")).willReturn(okJson("{}")));}
 @AfterAll static void stop(){wire.stop();}
 static IntStream ids(){return IntStream.rangeClosed(1,50);}
 static IntStream missing(){return IntStream.rangeClosed(51,80);}
 static IntStream invalid(){return IntStream.rangeClosed(-20,0);}
 static IntStream orders(){return IntStream.rangeClosed(1,20);}
 String key(){return UUID.randomUUID().toString();}
 int stock(int id){return given().port(port).get("/inventory/"+id).then().statusCode(200).extract().path("stock");}
 io.restassured.response.Response order(String key,int id,int qty){return given().port(port).header("Idempotency-Key",key).contentType("application/json").body(java.util.Map.of("productId",id,"quantity",qty)).post("/orders");}
 @ParameterizedTest @MethodSource("ids") void catalogue(int id){given().port(port).get("/inventory/"+id).then().statusCode(200).body("id",org.hamcrest.Matchers.equalTo(id)).body("stock",greaterThanOrEqualTo(0));}
 @ParameterizedTest @MethodSource("missing") void missingProduct(int id){given().port(port).get("/inventory/"+id).then().statusCode(404);}
 @ParameterizedTest @MethodSource("invalid") void invalidQuantity(int qty){order(key(),1,qty).then().statusCode(400);wire.verify(0,postRequestedFor(urlEqualTo("/charge")));}
 @ParameterizedTest @MethodSource("orders") void successfulOrder(int id){int before=stock(id);String k=key();order(k,id,2).then().statusCode(200).body("status",org.hamcrest.Matchers.equalTo("ACCEPTED"));assertEquals(before-2,stock(id));order(k,id,2).then().statusCode(200);assertEquals(before-2,stock(id));wire.verify(1,postRequestedFor(urlEqualTo("/charge")));order(k,id,3).then().statusCode(409);}
 @Test void rollback(){int before=stock(1);wire.stubFor(post(urlEqualTo("/charge")).atPriority(1).willReturn(serverError()));String k=key();order(k,1,2).then().statusCode(502);assertEquals(before,stock(1));wire.resetAll();wire.stubFor(post(urlEqualTo("/charge")).willReturn(ok()));order(k,1,2).then().statusCode(200);assertEquals(before-2,stock(1));}
 @Test void broker(){while(rabbit.receive("orders")!=null){}String k=key();order(k,1,1).then().statusCode(200);assertEquals(k,rabbit.receiveAndConvert("orders",5000));}
 @Test void concurrentReplay()throws Exception{String k=key();int before=stock(2);var pool=Executors.newFixedThreadPool(4);try{var tasks=new java.util.ArrayList<Callable<Integer>>();for(int i=0;i<4;i++)tasks.add(()->order(k,2,1).statusCode());for(var f:pool.invokeAll(tasks))assertEquals(200,f.get());assertEquals(before-1,stock(2));wire.verify(1,postRequestedFor(urlEqualTo("/charge")));}finally{pool.shutdownNow();}}
}