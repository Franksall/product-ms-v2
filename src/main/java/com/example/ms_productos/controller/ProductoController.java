package com.example.ms_productos.controller;

import com.example.ms_productos.model.Producto;
import com.example.ms_productos.service.ProductoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;


import org.springframework.kafka.core.KafkaTemplate;

@RestController
@RequestMapping("/api/productos")
public class ProductoController {

    @Autowired
    private ProductoService service;


    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;


    private static final String TOPIC_NAME = "topic-productos-write";



    // GET /api/productos
    @GetMapping
    public Flux<Producto> getAllProductos() {
        return service.findAll();
    }

    // GET /api/productos/{id}
    @GetMapping("/{id}")
    public Mono<ResponseEntity<Producto>> getProductoById(@PathVariable Long id) {
        return service.findById(id)
                .map(producto -> ResponseEntity.ok(producto))
                .defaultIfEmpty(ResponseEntity.notFound().build());
    }

    // GET /api/productos/bajo-stock
    @GetMapping("/bajo-stock")
    public Flux<Producto> getProductosBajoStock(@RequestParam Integer minimo) {
        return service.findBajoStock(minimo);
    }

    // ===============================================
    // OPERACIONES DE ESCRITURA (POST, PUT, DELETE) -
    // ===============================================

    // POST /api/productos
    @PostMapping
    public Mono<ResponseEntity<Void>> createProducto(@RequestBody Producto producto) {

        System.out.println("==> (API V2) WRITE Recibido: " + producto.getNombre());


        // return service.save(producto);


        return Mono.fromRunnable(() -> {
                    try {
                        kafkaTemplate.send(TOPIC_NAME, producto);
                        System.out.println("==> (API V2) Enviado a Kafka.");
                    } catch (Exception e) {

                        throw new RuntimeException("Error al enviar a Kafka", e);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic()) // < Le dice a Spring que lo haga en otro hilo
                .then(Mono.just(new ResponseEntity<Void>(HttpStatus.ACCEPTED))) // <Devuelve 202 ACCEPTED
                .onErrorReturn(new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR)); //  Kafka falló
    }

    // PUT /api/productos/{id}
    @PutMapping("/{id}")
    public Mono<ResponseEntity<Void>> updateProducto(@PathVariable Long id, @RequestBody Producto producto) {

        // Asignamos el ID al objeto antes de enviarlo
        producto.setId(id);
        System.out.println("==> (API V2) UPDATE Recibido para ID: " + id);

        // Mismo patrón: enviar a Kafka y devolver 202
        return Mono.fromRunnable(() -> {
                    try {
                        // Enviamos el objeto completo. El consumidor se encargará de actualizar.
                        kafkaTemplate.send(TOPIC_NAME, producto);
                        System.out.println("==> (API V2) Update enviado a Kafka.");
                    } catch (Exception e) {
                        throw new RuntimeException("Error al enviar a Kafka", e);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic())
                .then(Mono.just(new ResponseEntity<Void>(HttpStatus.ACCEPTED)))
                .onErrorReturn(new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR));
    }

    // DELETE /api/productos/{id}
    @DeleteMapping("/{id}")
    public Mono<ResponseEntity<Void>> deleteProducto(@PathVariable Long id) {

        System.out.println("==> (API V2) DELETE Recibido para ID: " + id);


        Producto productoEliminado = new Producto();
        productoEliminado.setId(id);
        productoEliminado.setNombre("DELETE_EVENT");

        return Mono.fromRunnable(() -> {
                    try {
                        kafkaTemplate.send(TOPIC_NAME, productoEliminado);
                        System.out.println("==> (API V2) Delete enviado a Kafka.");
                    } catch (Exception e) {
                        throw new RuntimeException("Error al enviar a Kafka", e);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic())
                .then(Mono.just(new ResponseEntity<Void>(HttpStatus.ACCEPTED)))
                .onErrorReturn(new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR));
    }

    // PUT /api/productos/{id}/stock

    @PutMapping("/{id}/stock")
    public Mono<ResponseEntity<Void>> actualizarStock(@PathVariable Long id, @RequestParam Integer cantidad) {

        System.out.println("==> (API V2) UPDATE STOCK Recibido para ID: " + id);

        Producto stockUpdateEvent = new Producto();
        stockUpdateEvent.setId(id);
        stockUpdateEvent.setStock(cantidad);
        stockUpdateEvent.setNombre("STOCK_UPDATE_EVENT");

        return Mono.fromRunnable(() -> {
                    try {
                        kafkaTemplate.send(TOPIC_NAME, stockUpdateEvent);
                        System.out.println("==> (API V2) Stock Update enviado a Kafka.");
                    } catch (Exception e) {
                        throw new RuntimeException("Error al enviar a Kafka", e);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic())
                .then(Mono.just(new ResponseEntity<Void>(HttpStatus.ACCEPTED)))
                .onErrorReturn(new ResponseEntity<>(HttpStatus.INTERNAL_SERVER_ERROR));
    }
}