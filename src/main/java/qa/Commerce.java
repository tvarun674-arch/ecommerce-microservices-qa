package qa;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.RestClient;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
@SpringBootApplication
@RestController
public class Commerce {
 public static void main(String[] args){SpringApplication.run(Commerce.class,args);}
 final JdbcTemplate db; final RabbitTemplate rabbit; final RestClient payment;
 public Commerce(JdbcTemplate db,RabbitTemplate rabbit,@Value("${payment.url}") String url){this.db=db;this.rabbit=rabbit;this.payment=RestClient.builder().requestFactory(new org.springframework.http.client.SimpleClientHttpRequestFactory()).baseUrl(url).build();}
 @Bean Queue orders(){return new Queue("orders",true);}
 @GetMapping("/health") Map<String,String> health(){return Map.of("status","ok");}
 @GetMapping("/inventory/{id}") Map<String,Object> inventory(@PathVariable int id){var rows=db.queryForList("select id,stock from inventory where id=?",id);if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);return rows.get(0);}
 record Order(int productId,int quantity){}
 @PostMapping("/orders") @Transactional public Map<String,Object> order(@RequestHeader("Idempotency-Key") String key,@RequestBody Order order){
 if(key.isBlank()||key.length()>100||order.quantity()<1||order.quantity()>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
 db.queryForList("select pg_advisory_xact_lock(hashtext(?))",key);
 var existing=db.queryForList("select id,product_id,quantity from purchases where id=?",key);
 if(!existing.isEmpty()){var row=existing.get(0);if(!row.get("product_id").equals(order.productId())||!row.get("quantity").equals(order.quantity()))throw new ResponseStatusException(HttpStatus.CONFLICT);return Map.of("id",key,"status","ACCEPTED");}
 if(db.update("update inventory set stock=stock-? where id=? and stock>=?",order.quantity(),order.productId(),order.quantity())!=1)throw new ResponseStatusException(HttpStatus.CONFLICT);
 try{payment.post().uri("/charge").contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(Map.of("id",key,"quantity",order.quantity())).retrieve().toBodilessEntity();}catch(Exception e){org.slf4j.LoggerFactory.getLogger(Commerce.class).warn("Payment request failed",e);throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"payment failed");}
 db.update("insert into purchases(id,product_id,quantity) values (?,?,?)",key,order.productId(),order.quantity());
 rabbit.convertAndSend("orders",key);
 return Map.of("id",key,"status","ACCEPTED");
 }
}