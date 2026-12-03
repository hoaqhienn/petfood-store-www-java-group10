-- =============================================================================
-- PetFood Store (Nhóm 10): script tạo CSDL PostgreSQL 17 + pgvector
--
-- File này được sinh tự động bằng pg_dump --schema-only từ một database trống
-- sau khi áp dụng lần lượt các migration Flyway V1..V10 trong
-- backend/src/main/resources/db/migration. Nguồn chuẩn vẫn là các migration;
-- khi thêm migration mới, hãy sinh lại file này.
--
-- Khi chạy ứng dụng bình thường KHÔNG cần file này: backend tự chạy Flyway lúc
-- khởi động. File dùng để xem cấu trúc hoặc tạo CSDL bằng tay, ví dụ:
--   createdb petfood_manual
--   psql -v ON_ERROR_STOP=1 -d petfood_manual -f database/schema.sql
-- Không nạp file này vào database mà backend sẽ dùng với Flyway: Flyway sẽ từ
-- chối một schema đã có bảng nhưng chưa có lịch sử migration.
-- Yêu cầu: extension "vector" (image pgvector/pgvector:pg17 đã có sẵn).
-- =============================================================================

--
-- PostgreSQL database dump
--

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: vector; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA public;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: behavior_event; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.behavior_event (
    id bigint NOT NULL,
    event_id uuid NOT NULL,
    name text NOT NULL,
    subject_key text NOT NULL,
    anon_token text NOT NULL,
    user_id bigint,
    product_id bigint,
    impression_id uuid,
    metadata jsonb DEFAULT '{}'::jsonb NOT NULL,
    client_time timestamp with time zone,
    server_received_at timestamp with time zone DEFAULT now() NOT NULL,
    is_demo boolean DEFAULT false NOT NULL
);

--
-- Name: behavior_event_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.behavior_event ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.behavior_event_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: category; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.category (
    id bigint NOT NULL,
    name text NOT NULL,
    slug text NOT NULL,
    status text NOT NULL,
    version bigint DEFAULT 0 NOT NULL
);

--
-- Name: category_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.category ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.category_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: checkout_request; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.checkout_request (
    customer_id bigint NOT NULL,
    idempotency_key text NOT NULL,
    fingerprint text NOT NULL,
    cart_token text NOT NULL,
    cart_revision bigint NOT NULL,
    order_id uuid NOT NULL
);

--
-- Name: consent_preference; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.consent_preference (
    subject_key text NOT NULL,
    user_id bigint,
    analytics boolean NOT NULL,
    personalization boolean NOT NULL,
    policy_version text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: customer_order; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customer_order (
    id uuid NOT NULL,
    order_code text NOT NULL,
    customer_id bigint NOT NULL,
    status text DEFAULT 'PENDING'::text NOT NULL,
    payment_method text DEFAULT 'COD'::text NOT NULL,
    payment_status text DEFAULT 'UNPAID'::text NOT NULL,
    recipient_name text NOT NULL,
    phone text NOT NULL,
    address_text text NOT NULL,
    subtotal numeric NOT NULL,
    shipping_fee numeric NOT NULL,
    grand_total numeric NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    paid_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL
);

--
-- Name: inventory_movement; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inventory_movement (
    id bigint NOT NULL,
    product_id bigint,
    sku_snapshot text NOT NULL,
    order_id uuid,
    actor_id bigint,
    delta integer NOT NULL,
    reason text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: inventory_movement_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.inventory_movement ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.inventory_movement_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: notification_outbox; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notification_outbox (
    id uuid NOT NULL,
    type text NOT NULL,
    aggregate_id bigint NOT NULL,
    payload jsonb DEFAULT '{}'::jsonb NOT NULL,
    status text DEFAULT 'PENDING'::text NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp with time zone DEFAULT now() NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    sent_at timestamp with time zone
);

--
-- Name: order_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.order_history (
    id bigint NOT NULL,
    order_id uuid NOT NULL,
    actor_id bigint,
    action text NOT NULL,
    to_status text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    reason text,
    from_status text,
    sku_snapshot text,
    quantity_change integer
);

--
-- Name: order_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.order_history ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.order_history_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: order_item; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.order_item (
    order_id uuid NOT NULL,
    product_id bigint NOT NULL,
    sku_snapshot text NOT NULL,
    name_snapshot text NOT NULL,
    unit_price numeric NOT NULL,
    quantity integer NOT NULL,
    line_total numeric NOT NULL
);

--
-- Name: pet_profile; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.pet_profile (
    id bigint NOT NULL,
    owner_id bigint NOT NULL,
    name text NOT NULL,
    species text NOT NULL,
    birth_date date,
    estimated_age_months integer,
    weight_grams integer,
    preferences text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    version bigint DEFAULT 0 NOT NULL
);

--
-- Name: pet_profile_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.pet_profile ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.pet_profile_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: product; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.product (
    id bigint NOT NULL,
    category_id bigint NOT NULL,
    sku text NOT NULL,
    name text NOT NULL,
    description text NOT NULL,
    species text NOT NULL,
    life_stage text NOT NULL,
    brand text NOT NULL,
    weight_grams integer NOT NULL,
    price numeric(18,0) NOT NULL,
    available_stock integer NOT NULL,
    image_url text,
    status text NOT NULL,
    content_version bigint DEFAULT 0 NOT NULL,
    version bigint DEFAULT 0 NOT NULL
);

--
-- Name: product_embedding; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.product_embedding (
    product_id bigint NOT NULL,
    model_id text NOT NULL,
    content_version bigint NOT NULL,
    embedding public.vector(768) NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: product_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.product ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.product_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: recommendation_impression; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.recommendation_impression (
    impression_id uuid NOT NULL,
    recommendation_id uuid NOT NULL,
    subject_key text NOT NULL,
    anon_token text NOT NULL,
    user_id bigint,
    product_id bigint,
    "position" integer NOT NULL,
    personalized boolean NOT NULL,
    is_demo boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: user_account; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_account (
    id bigint NOT NULL,
    email_normalized text NOT NULL,
    display_name text NOT NULL,
    password_hash text NOT NULL,
    phone text,
    role text NOT NULL,
    status text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    version bigint DEFAULT 0 NOT NULL
);

--
-- Name: user_account_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.user_account ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.user_account_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: behavior_event behavior_event_event_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.behavior_event
    ADD CONSTRAINT behavior_event_event_id_key UNIQUE (event_id);

--
-- Name: behavior_event behavior_event_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.behavior_event
    ADD CONSTRAINT behavior_event_pkey PRIMARY KEY (id);

--
-- Name: category category_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_pkey PRIMARY KEY (id);

--
-- Name: category category_slug_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.category
    ADD CONSTRAINT category_slug_key UNIQUE (slug);

--
-- Name: checkout_request checkout_request_cart_token_cart_revision_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_request
    ADD CONSTRAINT checkout_request_cart_token_cart_revision_key UNIQUE (cart_token, cart_revision);

--
-- Name: checkout_request checkout_request_order_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_request
    ADD CONSTRAINT checkout_request_order_id_key UNIQUE (order_id);

--
-- Name: checkout_request checkout_request_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_request
    ADD CONSTRAINT checkout_request_pkey PRIMARY KEY (customer_id, idempotency_key);

--
-- Name: consent_preference consent_preference_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.consent_preference
    ADD CONSTRAINT consent_preference_pkey PRIMARY KEY (subject_key);

--
-- Name: customer_order customer_order_order_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_order
    ADD CONSTRAINT customer_order_order_code_key UNIQUE (order_code);

--
-- Name: customer_order customer_order_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_order
    ADD CONSTRAINT customer_order_pkey PRIMARY KEY (id);

--
-- Name: inventory_movement inventory_movement_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventory_movement
    ADD CONSTRAINT inventory_movement_pkey PRIMARY KEY (id);

--
-- Name: notification_outbox notification_outbox_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_outbox
    ADD CONSTRAINT notification_outbox_pkey PRIMARY KEY (id);

--
-- Name: order_history order_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_history
    ADD CONSTRAINT order_history_pkey PRIMARY KEY (id);

--
-- Name: order_item order_item_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_item
    ADD CONSTRAINT order_item_pkey PRIMARY KEY (order_id, product_id);

--
-- Name: pet_profile pet_profile_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pet_profile
    ADD CONSTRAINT pet_profile_pkey PRIMARY KEY (id);

--
-- Name: product_embedding product_embedding_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.product_embedding
    ADD CONSTRAINT product_embedding_pkey PRIMARY KEY (product_id, model_id);

--
-- Name: product product_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.product
    ADD CONSTRAINT product_pkey PRIMARY KEY (id);

--
-- Name: product product_sku_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.product
    ADD CONSTRAINT product_sku_key UNIQUE (sku);

--
-- Name: recommendation_impression recommendation_impression_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recommendation_impression
    ADD CONSTRAINT recommendation_impression_pkey PRIMARY KEY (impression_id);

--
-- Name: user_account user_account_email_normalized_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_account
    ADD CONSTRAINT user_account_email_normalized_key UNIQUE (email_normalized);

--
-- Name: user_account user_account_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_account
    ADD CONSTRAINT user_account_pkey PRIMARY KEY (id);

--
-- Name: behavior_event_impression_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX behavior_event_impression_idx ON public.behavior_event USING btree (impression_id) WHERE (impression_id IS NOT NULL);

--
-- Name: behavior_event_received_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX behavior_event_received_idx ON public.behavior_event USING btree (server_received_at);

--
-- Name: behavior_event_subject_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX behavior_event_subject_idx ON public.behavior_event USING btree (subject_key, server_received_at);

--
-- Name: customer_order_history_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX customer_order_history_idx ON public.customer_order USING btree (customer_id, created_at DESC, id DESC);

--
-- Name: notification_outbox_due_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX notification_outbox_due_idx ON public.notification_outbox USING btree (status, next_attempt_at);

--
-- Name: pet_profile_owner_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX pet_profile_owner_idx ON public.pet_profile USING btree (owner_id, id);

--
-- Name: product_category_status_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX product_category_status_idx ON public.product USING btree (category_id, status);

--
-- Name: product_embedding_hnsw_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX product_embedding_hnsw_idx ON public.product_embedding USING hnsw (embedding public.vector_cosine_ops);

--
-- Name: recommendation_impression_created_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX recommendation_impression_created_idx ON public.recommendation_impression USING btree (created_at);

--
-- Name: recommendation_impression_subject_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX recommendation_impression_subject_idx ON public.recommendation_impression USING btree (subject_key);

--
-- Name: behavior_event behavior_event_product_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.behavior_event
    ADD CONSTRAINT behavior_event_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.product(id) ON DELETE SET NULL;

--
-- Name: behavior_event behavior_event_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.behavior_event
    ADD CONSTRAINT behavior_event_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.user_account(id) ON DELETE CASCADE;

--
-- Name: checkout_request checkout_request_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_request
    ADD CONSTRAINT checkout_request_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.user_account(id) ON DELETE RESTRICT;

--
-- Name: checkout_request checkout_request_order_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_request
    ADD CONSTRAINT checkout_request_order_id_fkey FOREIGN KEY (order_id) REFERENCES public.customer_order(id) ON DELETE RESTRICT;

--
-- Name: consent_preference consent_preference_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.consent_preference
    ADD CONSTRAINT consent_preference_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.user_account(id) ON DELETE CASCADE;

--
-- Name: customer_order customer_order_customer_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_order
    ADD CONSTRAINT customer_order_customer_id_fkey FOREIGN KEY (customer_id) REFERENCES public.user_account(id) ON DELETE RESTRICT;

--
-- Name: inventory_movement inventory_movement_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventory_movement
    ADD CONSTRAINT inventory_movement_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.user_account(id) ON DELETE SET NULL;

--
-- Name: inventory_movement inventory_movement_order_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventory_movement
    ADD CONSTRAINT inventory_movement_order_id_fkey FOREIGN KEY (order_id) REFERENCES public.customer_order(id) ON DELETE RESTRICT;

--
-- Name: inventory_movement inventory_movement_product_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventory_movement
    ADD CONSTRAINT inventory_movement_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.product(id) ON DELETE SET NULL;

--
-- Name: order_history order_history_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_history
    ADD CONSTRAINT order_history_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.user_account(id) ON DELETE SET NULL;

--
-- Name: order_history order_history_order_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_history
    ADD CONSTRAINT order_history_order_id_fkey FOREIGN KEY (order_id) REFERENCES public.customer_order(id) ON DELETE RESTRICT;

--
-- Name: order_item order_item_order_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_item
    ADD CONSTRAINT order_item_order_id_fkey FOREIGN KEY (order_id) REFERENCES public.customer_order(id) ON DELETE RESTRICT;

--
-- Name: order_item order_item_product_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_item
    ADD CONSTRAINT order_item_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.product(id) ON DELETE RESTRICT;

--
-- Name: pet_profile pet_profile_owner_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.pet_profile
    ADD CONSTRAINT pet_profile_owner_id_fkey FOREIGN KEY (owner_id) REFERENCES public.user_account(id) ON DELETE CASCADE;

--
-- Name: product product_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.product
    ADD CONSTRAINT product_category_id_fkey FOREIGN KEY (category_id) REFERENCES public.category(id) ON DELETE RESTRICT;

--
-- Name: product_embedding product_embedding_product_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.product_embedding
    ADD CONSTRAINT product_embedding_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.product(id) ON DELETE CASCADE;

--
-- Name: recommendation_impression recommendation_impression_product_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recommendation_impression
    ADD CONSTRAINT recommendation_impression_product_id_fkey FOREIGN KEY (product_id) REFERENCES public.product(id) ON DELETE SET NULL;

--
-- Name: recommendation_impression recommendation_impression_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recommendation_impression
    ADD CONSTRAINT recommendation_impression_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.user_account(id) ON DELETE CASCADE;

--
-- PostgreSQL database dump complete
--
