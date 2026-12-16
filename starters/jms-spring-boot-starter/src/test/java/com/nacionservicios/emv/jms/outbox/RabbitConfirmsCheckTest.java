package com.nacionservicios.emv.jms.outbox;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class RabbitConfirmsCheckTest {

    @Test
    void verify_whenConfirmsReturnsAndMandatoryAreOn_thenPasses() {
        assertThatCode(() -> RabbitConfirmsCheck.verify(template(true, true, true))).doesNotThrowAnyException();
    }

    @Test
    void verify_whenPublisherConfirmsAreOff_thenFailsFast() {
        assertThatThrownBy(() -> RabbitConfirmsCheck.verify(template(false, true, true)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("publisher-confirm-type");
    }

    @Test
    void verify_whenPublisherReturnsAreOff_thenFailsFast() {
        assertThatThrownBy(() -> RabbitConfirmsCheck.verify(template(true, false, true)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("publisher-returns");
    }

    @Test
    void verify_whenTemplateIsNotMandatory_thenFailsFast() {
        assertThatThrownBy(() -> RabbitConfirmsCheck.verify(template(true, true, false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mandatory");
    }

    private static RabbitTemplate template(boolean confirms, boolean returns, boolean mandatory) {
        var factory = new CachingConnectionFactory();
        if (confirms) {
            factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        }
        factory.setPublisherReturns(returns);
        var template = new RabbitTemplate(factory);
        template.setMandatory(mandatory);
        return template;
    }
}
